package com.example.elderhealthexam.controller;

import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.entity.AppointmentLog;
import com.example.elderhealthexam.service.AppointmentLogService;
import com.example.elderhealthexam.service.AppointmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 预约状态日志接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/appointment-log")
@RequiredArgsConstructor
@Tag(name = "11-预约状态日志", description = "预约单的完整状态流转轨迹")
@SecurityRequirement(name = "Bearer")
public class AppointmentLogController {

    private final AppointmentLogService appointmentLogService;
    private final AppointmentService appointmentService;

    /**
     * 查询预约单的状态流转轨迹。
     *
     * <p><b>权限说明：</b>日志会暴露操作人姓名与备注，因此必须先校验当前用户
     * 是否有权查看这张预约单。这里复用 {@link AppointmentService#getDetail(Long)}，
     * 其内部已按角色做了可见性校验（管理员全部 / 医生仅本人 / 老人仅自己名下），
     * 越权时抛 403。若不校验，任何登录用户都能凭 appointmentId 遍历他人的流转日志。</p>
     */
    @GetMapping("/{appointmentId}")
    @Operation(summary = "查询预约单的状态流转轨迹",
            description = "需对该预约单有查看权限。按时间升序返回每一次状态变更：谁、在什么时候、把状态从 X 改成 Y、原因是什么")
    public Result<List<AppointmentLog>> listByAppointment(@PathVariable Long appointmentId) {
        // 先做可见性校验（越权抛 403），再返回日志
        appointmentService.getDetail(appointmentId);
        return Result.success(appointmentLogService.listByAppointment(appointmentId));
    }
}
