package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.ServiceReviewDTO;
import com.example.elderhealthexam.dto.ServiceReviewQuery;
import com.example.elderhealthexam.entity.ServiceReview;
import com.example.elderhealthexam.vo.DoctorRatingVO;
import com.example.elderhealthexam.vo.ServiceReviewVO;

import java.util.List;

/**
 * 服务评价服务。
 *
 * <p>老人/家属对「已完成」的上门体检服务进行评分与评价，形成服务质量闭环。</p>
 */
public interface ServiceReviewService extends IService<ServiceReview> {

    /** 分页查询评价（按角色限定数据范围与匿名脱敏） */
    Page<ServiceReviewVO> pageReview(ServiceReviewQuery query);

    /** 评价详情 */
    ServiceReviewVO getDetail(Long id);

    /**
     * 提交评价。
     *
     * <p>仅预约的提交人（老人/家属）可评价，且预约必须已完成，一单一评。</p>
     *
     * @param dto 评价参数
     * @return 新评价 ID
     */
    Long submitReview(ServiceReviewDTO dto);

    /**
     * 回复评价（管理员或该单医生）。
     *
     * @param reviewId     评价 ID
     * @param replyContent 回复内容
     */
    void replyReview(Long reviewId, String replyContent);

    /** 查询某预约单的评价，不存在返回 null */
    ServiceReviewVO getByAppointment(Long appointmentId);

    /**
     * 医护人员的评分汇总。
     *
     * @param doctorId 医护人员 ID，为空则统计全部
     * @return 评分汇总列表
     */
    List<DoctorRatingVO> doctorRatings(Long doctorId);
}
