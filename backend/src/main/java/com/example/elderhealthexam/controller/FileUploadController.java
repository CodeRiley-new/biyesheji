package com.example.elderhealthexam.controller;

import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.vo.FileUploadVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 文件上传接口（体检报告附件）。
 *
 * <p>文件保存到 {@code file.upload-dir} 指定的本地目录，按日期分目录存放，
 * 返回相对路径可直接作为体检报告的 {@code reportUrl} 提交。
 * 通过 {@code /uploads/**} 静态资源映射对外访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/file")
@Tag(name = "09-文件上传", description = "体检报告附件上传")
@SecurityRequirement(name = "Bearer")
public class FileUploadController {

    /** 允许的扩展名 */
    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "jpg", "jpeg", "png", "webp");

    /** 最大 20MB，与 application.yml 的 multipart 限制保持一致 */
    private static final long MAX_SIZE = 20L * 1024 * 1024;

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @PostMapping("/upload")
    @Operation(summary = "上传体检报告附件",
            description = "支持 pdf / jpg / jpeg / png / webp，最大 20MB。返回的 url 可直接用于提交体检报告")
    @PreAuthorize("hasAnyRole('DOCTOR', 'COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<FileUploadVO> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上传文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件大小不能超过 20MB");
        }

        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "unknown" : file.getOriginalFilename());

        // 扩展名校验，避免上传可执行文件
        String ext = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            ext = originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "只支持 pdf、jpg、jpeg、png、webp 格式，当前为：" + (ext.isEmpty() ? "无扩展名" : ext));
        }

        // 按日期分目录，文件名用 UUID 防止覆盖与路径穿越
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path dir = Paths.get(uploadDir, datePath).toAbsolutePath().normalize();

        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(storedName);
            file.transferTo(target.toFile());

            String url = "/uploads/" + datePath + "/" + storedName;
            log.info("上传文件成功, original={}, stored={}, size={}", originalName, url, file.getSize());
            return Result.success("上传成功",
                    new FileUploadVO(originalName, url, file.getSize(), file.getContentType()));
        } catch (IOException e) {
            log.error("文件保存失败, original={}", originalName, e);
            throw new BusinessException(ResultCode.FAILED, "文件保存失败，请稍后重试");
        }
    }
}
