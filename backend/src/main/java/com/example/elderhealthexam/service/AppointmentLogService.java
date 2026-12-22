package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.entity.AppointmentLog;

import java.util.List;

/**
 * 预约状态日志服务。
 *
 * <p>由预约状态机在每次状态流转时调用 {@link #record} 写入日志，
 * 对外提供按预约单查询完整流转轨迹的能力。</p>
 */
public interface AppointmentLogService extends IService<AppointmentLog> {

    /**
     * 记录一次状态变更。
     *
     * @param appointmentId 预约单 ID
     * @param appointmentNo 预约单号（冗余，可为 null）
     * @param fromStatus    变更前状态
     * @param toStatus      变更后状态
     * @param action        操作名称，如「派单」「接单」
     * @param remark        备注，如取消原因
     */
    void record(Long appointmentId, String appointmentNo,
                Integer fromStatus, Integer toStatus,
                String action, String remark);

    /**
     * 查询某预约单的完整状态流转轨迹（按时间升序）。
     *
     * @param appointmentId 预约单 ID
     * @return 日志列表
     */
    List<AppointmentLog> listByAppointment(Long appointmentId);
}
