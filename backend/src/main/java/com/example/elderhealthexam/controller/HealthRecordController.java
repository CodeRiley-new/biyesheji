package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.HealthRecordDTO;
import com.example.elderhealthexam.dto.HealthRecordQuery;
import com.example.elderhealthexam.service.HealthRecordService;
import com.example.elderhealthexam.vo.HealthRecordVO;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 体检报告管理接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/health-record")
@RequiredArgsConstructor
@Tag(name = "06-体检报告", description = "体检报告的提交、修改与查询")
@SecurityRequirement(name = "Bearer")
public class HealthRecordController {

    private final HealthRecordService healthRecordService;

    @GetMapping("/page")
    @Operation(summary = "分页查询体检报告",
            description = "按角色限定范围：医生看自己出具的，老人/家属看自己名下的，管理员看全部")
    public Result<Page<HealthRecordVO>> page(HealthRecordQuery query) {
        return Result.success(healthRecordService.pageRecord(query));
    }

    @GetMapping("/{id}")
    @Operation(summary = "报告详情")
    public Result<HealthRecordVO> detail(@PathVariable Long id) {
        return Result.success(healthRecordService.getDetail(id));
    }

    @GetMapping("/by-appointment/{appointmentId}")
    @Operation(summary = "按预约单查询报告", description = "不存在时 data 为 null，前端可据此判断报告是否已出具")
    public Result<HealthRecordVO> byAppointment(@PathVariable Long appointmentId) {
        return Result.success(healthRecordService.getByAppointmentId(appointmentId));
    }

    @PostMapping
    @Operation(summary = "提交体检报告",
            description = "仅接单的医护人员可提交。提交成功后预约单自动流转为「已完成」。BMI 由身高体重自动计算")
    @PreAuthorize("hasAnyRole('DOCTOR', 'SYS_ADMIN')")
    public Result<Long> submit(@Valid @RequestBody HealthRecordDTO dto) {
        return Result.success("报告提交成功", healthRecordService.submitRecord(dto));
    }

    @PutMapping
    @Operation(summary = "修改体检报告", description = "只能修改自己出具的报告（管理员不限）")
    @PreAuthorize("hasAnyRole('DOCTOR', 'SYS_ADMIN')")
    public Result<Void> update(@Valid @RequestBody HealthRecordDTO dto) {
        healthRecordService.updateRecord(dto);
        return Result.success("修改成功", null);
    }
}
