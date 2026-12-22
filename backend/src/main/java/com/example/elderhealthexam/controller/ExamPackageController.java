package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.ExamPackageDTO;
import com.example.elderhealthexam.dto.PageQuery;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.vo.ExamPackageDetailVO;
import com.example.elderhealthexam.vo.PackageItemVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 体检套餐管理接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/package")
@RequiredArgsConstructor
@Tag(name = "03-体检套餐", description = "体检套餐的增删改查与上下架")
@SecurityRequirement(name = "Bearer")
public class ExamPackageController {

    private final ExamPackageService examPackageService;

    @GetMapping("/page")
    @Operation(summary = "分页查询套餐")
    public Result<Page<ExamPackage>> page(PageQuery query,
                                          @Parameter(description = "状态过滤：1-启用，0-停用，不传查全部")
                                          @RequestParam(required = false) Integer status) {
        return Result.success(examPackageService.pagePackage(query, status));
    }

    @GetMapping("/enabled")
    @Operation(summary = "启用中的套餐列表", description = "供预约下单时的套餐下拉选择使用")
    public Result<List<ExamPackage>> enabled() {
        return Result.success(examPackageService.listEnabled());
    }

    @GetMapping("/{id}")
    @Operation(summary = "套餐详情")
    public Result<ExamPackage> detail(@PathVariable Long id) {
        return Result.success(examPackageService.getDetail(id));
    }

    @GetMapping("/{id}/with-items")
    @Operation(summary = "套餐详情（含项目清单）",
            description = "联查套餐-项目关联与项目字典，返回结构化的项目列表、项目数量与按单项累加的总价")
    public Result<ExamPackageDetailVO> detailWithItems(@PathVariable Long id) {
        return Result.success(examPackageService.getDetailWithItems(id));
    }

    @GetMapping("/{id}/items")
    @Operation(summary = "查询套餐包含的项目清单")
    public Result<List<PackageItemVO>> items(@PathVariable Long id) {
        return Result.success(examPackageService.listPackageItems(id));
    }

    @PutMapping("/{id}/items")
    @Operation(summary = "设置套餐包含的项目",
            description = "传项目 ID 列表，服务端原子重建关联（先删后插）。传空数组表示清空")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> saveItems(@PathVariable Long id, @RequestBody List<Long> itemIds) {
        examPackageService.savePackageItems(id, itemIds);
        return Result.success("项目组成已更新", null);
    }

    @PostMapping
    @Operation(summary = "新增套餐", description = "套餐编码不填会自动生成")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Long> create(@Valid @RequestBody ExamPackageDTO dto) {
        return Result.success("新增成功", examPackageService.createPackage(dto));
    }

    @PutMapping
    @Operation(summary = "修改套餐")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> update(@Valid @RequestBody ExamPackageDTO dto) {
        examPackageService.updatePackage(dto);
        return Result.success("修改成功", null);
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "启用/停用套餐")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> changeStatus(@PathVariable Long id,
                                     @Parameter(description = "1-启用，0-停用") @RequestParam Integer status) {
        examPackageService.changeStatus(id, status);
        return Result.success(status == 1 ? "已启用" : "已停用", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除套餐", description = "已被预约引用的套餐不允许删除，请改用停用")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        examPackageService.deletePackage(id);
        return Result.success("删除成功", null);
    }
}
