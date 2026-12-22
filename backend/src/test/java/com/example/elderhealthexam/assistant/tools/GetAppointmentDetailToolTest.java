package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.service.AppointmentLogService;
import com.example.elderhealthexam.service.AppointmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * getAppointmentDetail 工具角色校验测试。
 */
class GetAppointmentDetailToolTest {

    private AppointmentService appointmentService;
    private AppointmentLogService appointmentLogService;
    private GetAppointmentDetailTool tool;

    @BeforeEach
    void setUp() {
        appointmentService = mock(AppointmentService.class);
        appointmentLogService = mock(AppointmentLogService.class);
        tool = new GetAppointmentDetailTool(appointmentService, appointmentLogService);
    }

    @Test
    @DisplayName("DOCTOR 角色调用预约详情工具被拒绝，且不会查询数据")
    void shouldRejectDoctorRole() {
        ToolContext context = new ToolContext();
        context.setUserId(3L);
        context.setRole("DOCTOR");
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("appointmentId", 100L);

        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("无权"));
        verify(appointmentService, never()).getDetail(100L);
        verify(appointmentLogService, never()).listByAppointment(100L);
    }
}
