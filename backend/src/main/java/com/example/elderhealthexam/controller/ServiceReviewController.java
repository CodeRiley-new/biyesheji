package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.ServiceReviewDTO;
import com.example.elderhealthexam.dto.ServiceReviewQuery;
import com.example.elderhealthexam.service.ServiceReviewService;
import com.example.elderhealthexam.vo.DoctorRatingVO;
import com.example.elderhealthexam.vo.ServiceReviewVO;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 服务评价接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/review")
@RequiredArgsConstructor
@Tag(name = "13-服务评价", description = "老人对上门体检服务的评分与评价")
@SecurityRequirement(name = "Bearer")
public class ServiceReviewController {

    private final ServiceReviewService serviceReviewService;

    @GetMapping("/page")
    @Operation(summary = "分页查询评价",
            description = "管理员看全部；医生看评价自己的；老人/家属看自己提交的。匿名评价会隐藏评价人姓名")
    public Result<Page<ServiceReviewVO>> page(ServiceReviewQuery query) {
        return Result.success(serviceReviewService.pageReview(query));
    }

    @GetMapping("/{id}")
    @Operation(summary = "评价详情")
    public Result<ServiceReviewVO> detail(@PathVariable Long id) {
        return Result.success(serviceReviewService.getDetail(id));
    }

    @GetMapping("/by-appointment/{appointmentId}")
    @Operation(summary = "按预约单查询评价", description = "未评价时 data 为 null")
    public Result<ServiceReviewVO> byAppointment(@PathVariable Long appointmentId) {
        return Result.success(serviceReviewService.getByAppointment(appointmentId));
    }

    @PostMapping
    @Operation(summary = "提交评价",
            description = "仅预约提交人可评价，且预约必须「已完成」；一单一评，重复评价会被拒绝")
    public Result<Long> submit(@Valid @RequestBody ServiceReviewDTO dto) {
        return Result.success("评价提交成功", serviceReviewService.submitReview(dto));
    }

    @PostMapping("/{id}/reply")
    @Operation(summary = "回复评价", description = "管理员可回复任意评价，医生只能回复评价自己的")
    @PreAuthorize("hasAnyRole('DOCTOR', 'COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<Void> reply(@PathVariable Long id,
                              @Parameter(description = "回复内容") @RequestParam String replyContent) {
        serviceReviewService.replyReview(id, replyContent);
        return Result.success("回复成功", null);
    }

    @GetMapping("/doctor-rating")
    @Operation(summary = "医护人员评分汇总",
            description = "返回各医生的评价数、平均分、好评率与差评数；传 doctorId 只看指定医生")
    public Result<List<DoctorRatingVO>> doctorRating(
            @Parameter(description = "医护人员 ID，不传返回全部") @RequestParam(required = false) Long doctorId) {
        return Result.success(serviceReviewService.doctorRatings(doctorId));
    }
}
