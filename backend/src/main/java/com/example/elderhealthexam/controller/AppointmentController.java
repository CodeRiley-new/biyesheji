package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.vo.AppointmentVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 预约管理接口 —— 系统核心业务。
 *
 * <p>状态流转：待派单 → 已派单 → 已接单 → 体检中 → 已完成 / 已取消。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/appointment")
@RequiredArgsConstructor
@Tag(name = "04-预约管理", description = "预约下单、派单、接单、状态流转与取消")
@SecurityRequirement(name = "Bearer")
public class AppointmentController {

    private final AppointmentService appointmentService;

    // ==================== 查询 ====================

    @GetMapping("/page")
    @Operation(summary = "分页查询预约",
            description = "按角色自动限定数据范围：管理员看全部，医生看派给自己的，老人/家属看自己名下的")
    public Result<Page<AppointmentVO>> page(AppointmentQuery query) {
        return Result.success(appointmentService.pageAppointment(query));
    }

    @GetMapping("/{id}")
    @Operation(summary = "预约详情")
    public Result<AppointmentVO> detail(@PathVariable Long id) {
        return Result.success(appointmentService.getDetail(id));
    }

    // ==================== 下单与修改 ====================

    @PostMapping
    @Operation(summary = "提交预约",
            description = "老人/家属为自己预约时可不传 elderlyId，后端自动取本人档案")
    public Result<Long> create(@Valid @RequestBody AppointmentDTO dto) {
        return Result.success("预约提交成功，等待社区管理员派单", appointmentService.createAppointment(dto));
    }

    @PutMapping
    @Operation(summary = "修改预约", description = "仅「待派单」状态的预约可修改")
    public Result<Void> update(@Valid @RequestBody AppointmentDTO dto) {
        appointmentService.updateAppointment(dto);
        return Result.success("修改成功", null);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "取消预约",
            description = "管理员可取消任意预约；老人/家属仅能在派单前取消自己提交的预约")
    public Result<Void> cancel(@PathVariable Long id,
                               @Parameter(description = "取消原因")
                               @RequestParam(required = false) String cancelReason) {
        appointmentService.cancelAppointment(id, cancelReason);
        return Result.success("已取消", null);
    }

    // ==================== 状态流转 ====================

    @PostMapping("/{id}/dispatch")
    @Operation(summary = "派单/改派",
            description = "仅社区管理员与系统管理员可操作。会校验医生排班与剩余名额，改派自动释放原医生名额")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> dispatch(@PathVariable Long id,
                                 @Parameter(description = "医护人员 ID") @RequestParam Long doctorId) {
        appointmentService.dispatch(id, doctorId);
        return Result.success("派单成功", null);
    }

    @PostMapping("/{id}/accept")
    @Operation(summary = "接单", description = "被派单的医护人员确认接单")
    @PreAuthorize("hasAnyRole('DOCTOR', 'SYS_ADMIN')")
    public Result<Void> accept(@PathVariable Long id) {
        appointmentService.accept(id);
        return Result.success("接单成功", null);
    }

    @PostMapping("/{id}/start")
    @Operation(summary = "开始体检", description = "医护人员已上门，开始采集数据")
    @PreAuthorize("hasAnyRole('DOCTOR', 'SYS_ADMIN')")
    public Result<Void> start(@PathVariable Long id) {
        appointmentService.startExam(id);
        return Result.success("已开始体检", null);
    }

    @PostMapping("/{id}/finish")
    @Operation(summary = "完成体检",
            description = "需要先提交体检报告；提交报告时也会自动完成，此接口供手动确认使用")
    @PreAuthorize("hasAnyRole('DOCTOR', 'SYS_ADMIN')")
    public Result<Void> finish(@PathVariable Long id) {
        appointmentService.finish(id);
        return Result.success("体检已完成", null);
    }
}
