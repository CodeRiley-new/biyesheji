package com.example.elderhealthexam.assistant.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.assistant.dto.FaqDTO;
import com.example.elderhealthexam.assistant.dto.FaqQuery;
import com.example.elderhealthexam.assistant.faq.FaqAdminService;
import com.example.elderhealthexam.assistant.vo.FaqVO;
import com.example.elderhealthexam.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * FAQ 知识库管理接口（仅系统管理员）。
 */
@RestController
@RequestMapping("/api/admin/ai-faq")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SYS_ADMIN')")
@Tag(name = "AI 助手 FAQ 管理", description = "FAQ 知识库维护与向量索引重建（仅系统管理员）")
@SecurityRequirement(name = "Bearer")
public class AiFaqController {

    private final FaqAdminService faqAdminService;

    @GetMapping("/page")
    @Operation(summary = "分页查询 FAQ", description = "返回每条 FAQ 是否已按当前向量模型建立索引")
    public Result<Page<FaqVO>> page(FaqQuery query) {
        return Result.success(faqAdminService.page(query));
    }

    @PostMapping
    @Operation(summary = "新增 FAQ", description = "新增后该 FAQ 为未索引状态，需重建索引后生效")
    public Result<Long> create(@RequestBody FaqDTO dto) {
        return Result.success("新增成功", faqAdminService.create(dto));
    }

    @PutMapping("/{id}")
    @Operation(summary = "修改 FAQ", description = "修改后旧向量会被删除，需重建索引后生效")
    public Result<Void> update(@PathVariable Long id, @RequestBody FaqDTO dto) {
        faqAdminService.update(id, dto);
        return Result.success("修改成功", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除 FAQ", description = "逻辑删除 FAQ 并删除对应向量")
    public Result<Void> delete(@PathVariable Long id) {
        faqAdminService.delete(id);
        return Result.success("删除成功", null);
    }

    @PostMapping("/reindex")
    @Operation(summary = "重建全部启用 FAQ 的向量索引")
    public Result<Map<String, Object>> reindex() {
        Map<String, Object> data = faqAdminService.reindex();
        String message = data.get("message") == null ? "操作完成" : String.valueOf(data.get("message"));
        return Result.success(message, data);
    }
}
