package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.DoctorScheduleDTO;
import com.example.elderhealthexam.dto.DoctorScheduleQuery;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.vo.DoctorScheduleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;

/**
 * 医护人员排班管理接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/schedule")
@RequiredArgsConstructor
@Tag(name = "05-医护排班", description = "医护人员排班管理与可预约班次查询")
@SecurityRequirement(name = "Bearer")
public class DoctorScheduleController {

    private final DoctorScheduleService doctorScheduleService;

    @GetMapping("/page")
    @Operation(summary = "分页查询排班", description = "医护人员只能查看自己的排班")
    public Result<Page<DoctorScheduleVO>> page(DoctorScheduleQuery query) {
        return Result.success(doctorScheduleService.pageSchedule(query));
    }

    @GetMapping("/by-date")
    @Operation(summary = "查询某天的可预约班次",
            description = "供派单时选择医生使用；onlyUsable=true 时只返回仍有剩余名额的班次")
    public Result<List<DoctorScheduleVO>> byDate(
            @Parameter(description = "排班日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "医护人员 ID") @RequestParam(required = false) Long doctorId,
            @Parameter(description = "是否只返回仍可接单的班次")
            @RequestParam(defaultValue = "false") boolean onlyUsable) {
        return Result.success(doctorScheduleService.listByDate(date, doctorId, onlyUsable));
    }

    @PostMapping
    @Operation(summary = "新增排班",
            description = "同一医生同一天的班次时间不允许重叠；被排班人必须是医护人员角色")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Long> create(@Valid @RequestBody DoctorScheduleDTO dto) {
        return Result.success("排班成功", doctorScheduleService.createSchedule(dto));
    }

    @PutMapping
    @Operation(summary = "修改排班", description = "最大接单数不能小于已接单数")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> update(@Valid @RequestBody DoctorScheduleDTO dto) {
        doctorScheduleService.updateSchedule(dto);
        return Result.success("修改成功", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除排班", description = "已被占用名额的班次不允许删除")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        doctorScheduleService.deleteSchedule(id);
        return Result.success("删除成功", null);
    }
}
