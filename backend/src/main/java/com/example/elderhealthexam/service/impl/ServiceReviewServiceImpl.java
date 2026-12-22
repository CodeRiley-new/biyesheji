package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.ServiceReviewDTO;
import com.example.elderhealthexam.dto.ServiceReviewQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ServiceReview;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.ServiceReviewMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.ServiceReviewService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.DoctorRatingVO;
import com.example.elderhealthexam.vo.ServiceReviewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 服务评价服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceReviewServiceImpl extends ServiceImpl<ServiceReviewMapper, ServiceReview>
        implements ServiceReviewService {

    private final AppointmentMapper appointmentMapper;
    private final ElderlyMapper elderlyMapper;
    private final UserMapper userMapper;

    @Override
    public Page<ServiceReviewVO> pageReview(ServiceReviewQuery query) {
        LambdaQueryWrapper<ServiceReview> wrapper = Wrappers.<ServiceReview>lambdaQuery()
                .eq(query.getDoctorId() != null, ServiceReview::getDoctorId, query.getDoctorId())
                .eq(query.getElderlyId() != null, ServiceReview::getElderlyId, query.getElderlyId())
                .eq(query.getOverallScore() != null, ServiceReview::getOverallScore, query.getOverallScore())
                .ge(query.getMinScore() != null, ServiceReview::getOverallScore, query.getMinScore())
                .isNull(query.getHasReply() != null && query.getHasReply() == 0, ServiceReview::getReplyContent)
                .isNotNull(query.getHasReply() != null && query.getHasReply() == 1, ServiceReview::getReplyContent)
                .orderByDesc(ServiceReview::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(ServiceReview::getContent, query.getKeyword().trim());
        }

        // 数据权限：医生只看评价自己的；老人/家属只看自己写的；管理员全部
        if (SecurityUtils.isDoctor()) {
            wrapper.eq(ServiceReview::getDoctorId, SecurityUtils.getCurrentUserId());
        } else if (SecurityUtils.isElder()) {
            wrapper.eq(ServiceReview::getReviewerId, SecurityUtils.getCurrentUserId());
        }

        Page<ServiceReview> entityPage = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        return toVoPage(entityPage);
    }

    /** 批量转换 VO，补齐老人/医生姓名并做匿名脱敏 */
    private Page<ServiceReviewVO> toVoPage(Page<ServiceReview> entityPage) {
        Page<ServiceReviewVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<ServiceReview> records = entityPage.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> elderlyIds = records.stream().map(ServiceReview::getElderlyId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> userIds = new ArrayList<>();
        records.forEach(r -> {
            if (r.getDoctorId() != null) {
                userIds.add(r.getDoctorId());
            }
        });

        Map<Long, Elderly> elderlyById = elderlyIds.isEmpty() ? Collections.emptyMap()
                : elderlyMapper.selectBatchIds(elderlyIds).stream()
                        .collect(Collectors.toMap(Elderly::getId, e -> e, (a, b) -> a));
        Map<Long, SysUser> userById = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds.stream().distinct().toList()).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));

        voPage.setRecords(records.stream().map(r -> {
            ServiceReviewVO vo = new ServiceReviewVO();
            BeanUtils.copyProperties(r, vo);
            vo.setScoreLabel(scoreLabel(r.getOverallScore()));

            Elderly e = r.getElderlyId() == null ? null : elderlyById.get(r.getElderlyId());
            if (e != null) {
                vo.setElderlyName(e.getName());
            }
            SysUser d = r.getDoctorId() == null ? null : userById.get(r.getDoctorId());
            if (d != null) {
                vo.setDoctorName(d.getRealName());
            }
            // 匿名评价不暴露评价人姓名
            if (r.getIsAnonymous() != null && r.getIsAnonymous() == 1) {
                vo.setReviewerName("匿名用户");
            }
            return vo;
        }).toList());
        return voPage;
    }

    /** 评分文本 */
    private String scoreLabel(Integer score) {
        if (score == null) {
            return null;
        }
        return switch (score) {
            case 5 -> "非常满意";
            case 4 -> "满意";
            case 3 -> "一般";
            case 2 -> "不满意";
            case 1 -> "非常不满意";
            default -> "未知";
        };
    }

    /**
     * 评价可见性校验。
     *
     * <p>评价包含老人姓名、评价人、评价内容，属于个人反馈信息，需按角色限定：</p>
     * <ul>
     *   <li>管理员：全部可见</li>
     *   <li>医护人员：仅评价自己的</li>
     *   <li>老人/家属：仅自己提交的，或自己名下老人的</li>
     * </ul>
     */
    private void assertReviewVisible(ServiceReview review) {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (SecurityUtils.isDoctor()) {
            if (!Objects.equals(review.getDoctorId(), currentUserId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该评价");
            }
            return;
        }
        // 老人/家属
        if (Objects.equals(review.getReviewerId(), currentUserId)) {
            return;
        }
        if (review.getElderlyId() != null) {
            Elderly e = elderlyMapper.selectById(review.getElderlyId());
            if (e != null && Objects.equals(e.getUserId(), currentUserId)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该评价");
    }

    @Override
    public ServiceReviewVO getDetail(Long id) {
        ServiceReview review = getById(id);
        if (review == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "评价不存在");
        }
        assertReviewVisible(review);
        Page<ServiceReview> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(review));
        return toVoPage(single).getRecords().get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitReview(ServiceReviewDTO dto) {
        Appointment appointment = appointmentMapper.selectById(dto.getAppointmentId());
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }

        // 只有已完成的服务才能评价
        if (!Appointment.Status.FINISHED.getCode().equals(appointment.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "只有已完成的预约才能评价");
        }

        // 只有下单人（老人/家属）可以评价
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (!SecurityUtils.isAdmin() && !Objects.equals(appointment.getFamilyId(), currentUserId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能评价自己提交的预约");
        }

        // 一单一评
        Long exists = count(Wrappers.<ServiceReview>lambdaQuery()
                .eq(ServiceReview::getAppointmentId, dto.getAppointmentId()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "该预约已评价，不能重复评价");
        }

        SysUser reviewer = SecurityUtils.getCurrentUser();

        ServiceReview review = new ServiceReview();
        BeanUtils.copyProperties(dto, review);
        review.setId(null);
        review.setAppointmentNo(appointment.getAppointmentNo());
        review.setElderlyId(appointment.getElderlyId());
        review.setDoctorId(appointment.getDoctorId());
        review.setReviewerId(currentUserId);
        review.setReviewerName(reviewer == null ? null : reviewer.getRealName());
        if (review.getIsAnonymous() == null) {
            review.setIsAnonymous(0);
        }
        review.setDeleted(0);
        save(review);

        log.info("提交服务评价, id={}, appointmentId={}, score={}",
                review.getId(), dto.getAppointmentId(), dto.getOverallScore());
        return review.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replyReview(Long reviewId, String replyContent) {
        ServiceReview review = getById(reviewId);
        if (review == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "评价不存在");
        }
        if (!StringUtils.hasText(replyContent)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "回复内容不能为空");
        }
        // 管理员可回复任意；医生只能回复评价自己的
        if (!SecurityUtils.isAdmin()) {
            if (!SecurityUtils.isDoctor()) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员或医护人员可以回复评价");
            }
            if (!Objects.equals(review.getDoctorId(), SecurityUtils.getCurrentUserId())) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只能回复评价自己的内容");
            }
        }

        ServiceReview update = new ServiceReview();
        update.setId(reviewId);
        update.setReplyContent(replyContent);
        update.setReplyTime(LocalDateTime.now());
        update.setReplyBy(SecurityUtils.getCurrentUserId());
        updateById(update);
        log.info("回复服务评价, id={}", reviewId);
    }

    @Override
    public ServiceReviewVO getByAppointment(Long appointmentId) {
        if (appointmentId == null) {
            return null;
        }
        ServiceReview review = getOne(Wrappers.<ServiceReview>lambdaQuery()
                .eq(ServiceReview::getAppointmentId, appointmentId)
                .last("LIMIT 1"));
        return review == null ? null : getDetail(review.getId());
    }

    @Override
    public List<DoctorRatingVO> doctorRatings(Long doctorId) {
        LambdaQueryWrapper<ServiceReview> wrapper = Wrappers.<ServiceReview>lambdaQuery()
                .eq(doctorId != null, ServiceReview::getDoctorId, doctorId)
                .isNotNull(ServiceReview::getDoctorId);
        List<ServiceReview> reviews = list(wrapper);
        if (reviews.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, List<ServiceReview>> byDoctor = reviews.stream()
                .collect(Collectors.groupingBy(ServiceReview::getDoctorId));
        Map<Long, SysUser> doctorById = userMapper.selectBatchIds(byDoctor.keySet()).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));

        List<DoctorRatingVO> result = new ArrayList<>();
        byDoctor.forEach((id, list) -> {
            DoctorRatingVO vo = new DoctorRatingVO();
            vo.setDoctorId(id);
            SysUser doc = doctorById.get(id);
            vo.setDoctorName(doc == null ? null : doc.getRealName());
            vo.setReviewCount((long) list.size());
            vo.setAvgOverallScore(avg(list, ServiceReview::getOverallScore));
            vo.setAvgAttitudeScore(avg(list, ServiceReview::getAttitudeScore));
            vo.setAvgProfessionalScore(avg(list, ServiceReview::getProfessionalScore));
            vo.setAvgPunctualityScore(avg(list, ServiceReview::getPunctualityScore));

            long good = list.stream().filter(r -> r.getOverallScore() != null && r.getOverallScore() >= 4).count();
            vo.setGoodRate(BigDecimal.valueOf(good)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(list.size()), 1, RoundingMode.HALF_UP));
            vo.setBadCount(list.stream()
                    .filter(r -> r.getOverallScore() != null && r.getOverallScore() <= 2).count());
            result.add(vo);
        });
        // 按平均分降序
        result.sort((a, b) -> {
            BigDecimal x = a.getAvgOverallScore() == null ? BigDecimal.ZERO : a.getAvgOverallScore();
            BigDecimal y = b.getAvgOverallScore() == null ? BigDecimal.ZERO : b.getAvgOverallScore();
            return y.compareTo(x);
        });
        return result;
    }

    /** 求某个评分维度的平均值（跳过 null） */
    private BigDecimal avg(List<ServiceReview> list,
                           java.util.function.Function<ServiceReview, Integer> getter) {
        List<Integer> values = list.stream().map(getter).filter(Objects::nonNull).toList();
        if (values.isEmpty()) {
            return null;
        }
        int sum = values.stream().mapToInt(Integer::intValue).sum();
        return BigDecimal.valueOf(sum)
                .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }
}
