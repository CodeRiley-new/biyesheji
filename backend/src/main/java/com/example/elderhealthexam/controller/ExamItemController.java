package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.ExamItemDTO;
import com.example.elderhealthexam.dto.ExamItemQuery;
import com.example.elderhealthexam.entity.ExamItem;
import com.example.elderhealthexam.service.ExamItemService;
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
 * 体检项目字典管理接口。
 *
 * <p>体检项目是可复用的原子项，套餐通过关联表组合引用这些项目。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/exam-item")
@RequiredArgsConstructor
@Tag(name = "10-体检项目", description = "体检项目字典的增删改查与启停用")
@SecurityRequirement(name = "Bearer")
public class ExamItemController {

    private final ExamItemService examItemService;

    @GetMapping("/page")
    @Operation(summary = "分页查询体检项目")
    public Result<Page<ExamItem>> page(ExamItemQuery query) {
        return Result.success(examItemService.pageItem(query));
    }

    @GetMapping("/enabled")
    @Operation(summary = "启用中的项目列表", description = "供套餐配置项目时选择")
    public Result<List<ExamItem>> enabled() {
        return Result.success(examItemService.listEnabled());
    }

    @GetMapping("/{id}")
    @Operation(summary = "体检项目详情")
    public Result<ExamItem> detail(@PathVariable Long id) {
        return Result.success(examItemService.getDetail(id));
    }

    @PostMapping
    @Operation(summary = "新增体检项目", description = "项目编码不填会自动生成")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Long> create(@Valid @RequestBody ExamItemDTO dto) {
        return Result.success("新增成功", examItemService.createItem(dto));
    }

    @PutMapping
    @Operation(summary = "修改体检项目")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> update(@Valid @RequestBody ExamItemDTO dto) {
        examItemService.updateItem(dto);
        return Result.success("修改成功", null);
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "启用/停用体检项目")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> changeStatus(@PathVariable Long id,
                                     @Parameter(description = "1-启用，0-停用") @RequestParam Integer status) {
        examItemService.changeStatus(id, status);
        return Result.success(status == 1 ? "已启用" : "已停用", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除体检项目", description = "被套餐引用时不允许删除，请改用停用")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        examItemService.deleteItem(id);
        return Result.success("删除成功", null);
    }
}
