package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.ElderlyDTO;
import com.example.elderhealthexam.dto.ElderlyQuery;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.service.ElderlyService;
import com.example.elderhealthexam.vo.ElderlyVO;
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
 * 老人档案管理接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/elderly")
@RequiredArgsConstructor
@Tag(name = "02-老人档案", description = "老人档案的增删改查")
@SecurityRequirement(name = "Bearer")
public class ElderlyController {

    private final ElderlyService elderlyService;

    @GetMapping("/page")
    @Operation(summary = "分页查询老人档案",
            description = "管理员可查看全部；老人/家属只能查看自己名下的档案")
    public Result<Page<ElderlyVO>> page(ElderlyQuery query) {
        return Result.success(elderlyService.pageElderly(query));
    }

    @GetMapping("/mine")
    @Operation(summary = "我名下的老人档案", description = "老人/家属下单时使用，返回当前账号绑定的档案列表")
    public Result<List<Elderly>> mine() {
        return Result.success(elderlyService.listMine());
    }

    @GetMapping("/{id}")
    @Operation(summary = "老人档案详情")
    public Result<ElderlyVO> detail(@PathVariable Long id) {
        return Result.success(elderlyService.getElderlyDetail(id));
    }

    @PostMapping
    @Operation(summary = "新增老人档案",
            description = "老人/家属建档会自动绑定到本人账号；管理员可指定关联账号")
    public Result<Long> create(@Valid @RequestBody ElderlyDTO dto) {
        return Result.success("建档成功", elderlyService.createElderly(dto));
    }

    @PutMapping
    @Operation(summary = "修改老人档案")
    public Result<Void> update(@Valid @RequestBody ElderlyDTO dto) {
        elderlyService.updateElderly(dto);
        return Result.success("修改成功", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除老人档案",
            description = "存在未完成预约时不允许删除")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        elderlyService.deleteElderly(id);
        return Result.success("删除成功", null);
    }

    @PutMapping("/{id}/owner")
    @Operation(summary = "变更档案归属账号",
            description = "仅管理员可操作。用于纠正错误绑定：例如某客户档案被误绑到某家属账号，"
                    + "导致该家属能看到这份档案。userId 不传表示解绑（改为无人认领，仅管理员可见）")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> changeOwner(@PathVariable Long id,
                                    @Parameter(description = "新的归属账号 ID；不传表示解绑")
                                    @RequestParam(required = false) Long userId) {
        elderlyService.changeOwner(id, userId);
        return Result.success(userId == null ? "已解绑归属" : "归属已变更", null);
    }
}
