package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.entity.AppointmentLog;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentLogMapper;
import com.example.elderhealthexam.service.AppointmentLogService;
import com.example.elderhealthexam.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * 预约状态日志服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentLogServiceImpl extends ServiceImpl<AppointmentLogMapper, AppointmentLog>
        implements AppointmentLogService {

    @Override
    public void record(Long appointmentId, String appointmentNo,
                       Integer fromStatus, Integer toStatus,
                       String action, String remark) {
        if (appointmentId == null) {
            return;
        }
        // 写日志失败不应影响主业务，因此这里自行捕获异常
        try {
            AppointmentLog entity = new AppointmentLog();
            entity.setAppointmentId(appointmentId);
            entity.setAppointmentNo(appointmentNo);
            entity.setFromStatus(fromStatus == null ? 0 : fromStatus);
            entity.setToStatus(toStatus == null ? 0 : toStatus);
            entity.setAction(action);
            entity.setRemark(remark);
            entity.setDeleted(0);

            SysUser operator = SecurityUtils.getCurrentUser();
            if (operator != null) {
                entity.setOperatorId(operator.getId());
                entity.setOperatorName(operator.getUsername());
                entity.setOperatorRole(operator.getRole());
            }
            save(entity);
        } catch (Exception e) {
            log.error("写入预约状态日志失败, appointmentId={}, action={}", appointmentId, action, e);
        }
    }

    @Override
    public List<AppointmentLog> listByAppointment(Long appointmentId) {
        if (appointmentId == null) {
            return Collections.emptyList();
        }
        return list(Wrappers.<AppointmentLog>lambdaQuery()
                .eq(AppointmentLog::getAppointmentId, appointmentId)
                .orderByAsc(AppointmentLog::getCreateTime)
                .orderByAsc(AppointmentLog::getId));
    }
}
