package com.example.elderhealthexam.controller;

import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.service.DashboardService;
import com.example.elderhealthexam.vo.DashboardVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 首页统计看板接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Tag(name = "08-统计看板", description = "首页概览统计数据")
@SecurityRequirement(name = "Bearer")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping
    @Operation(summary = "获取统计数据",
            description = "返回老人总数、各状态预约数量、近 7 天预约量趋势与最近预约列表，数据范围随登录角色变化")
    public Result<DashboardVO> dashboard() {
        return Result.success(dashboardService.getDashboard());
    }
}
