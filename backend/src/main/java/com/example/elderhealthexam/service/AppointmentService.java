package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.vo.AppointmentVO;

/**
 * 预约单服务 —— 系统核心业务。
 *
 * <p>状态流转（{@link Appointment.Status}）：</p>
 * <pre>
 * 待派单(0) ──派单──> 已派单(1) ──接单──> 已接单(2) ──开始体检──> 体检中(3) ──提交报告──> 已完成(4)
 *    │                    │                    │
 *    └────────────────────┴────────────────────┴──────> 已取消(5)
 * </pre>
 */
public interface AppointmentService extends IService<Appointment> {

    /** 分页查询预约（按角色自动限定数据范围） */
    Page<AppointmentVO> pageAppointment(AppointmentQuery query);

    /** 预约详情 */
    AppointmentVO getDetail(Long id);

    /** 老人/家属提交预约 */
    Long createAppointment(AppointmentDTO dto);

    /** 修改预约（仅待派单状态可改） */
    void updateAppointment(AppointmentDTO dto);

    /**
     * 取消预约。
     *
     * @param id           预约单 ID
     * @param cancelReason 取消原因
     */
    void cancelAppointment(Long id, String cancelReason);

    /**
     * 派单 / 改派。
     *
     * <p>会校验医护人员在该时段有可接单的排班，并占用一个名额；
     * 改派时会释放原医生的名额。</p>
     *
     * @param id       预约单 ID
     * @param doctorId 医护人员 ID
     */
    void dispatch(Long id, Long doctorId);

    /** 医护人员接单 */
    void accept(Long id);

    /** 医护人员开始上门体检 */
    void startExam(Long id);

    /** 完成体检（由报告提交后触发，或医生手动确认） */
    void finish(Long id);
}
