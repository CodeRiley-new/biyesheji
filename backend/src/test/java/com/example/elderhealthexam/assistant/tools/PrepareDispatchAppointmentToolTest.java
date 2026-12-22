package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.vo.AppointmentVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * prepareDispatchAppointment 工具测试。
 */
class PrepareDispatchAppointmentToolTest {

    private AppointmentService appointmentService;
    private UserService userService;
    private DoctorScheduleService doctorScheduleService;
    private ConfirmationService confirmationService;
    private PrepareDispatchAppointmentTool tool;
    private ToolContext context;
    private LocalDateTime time;
    private AppointmentVO appointment;

    @BeforeEach
    void setUp() {
        appointmentService = mock(AppointmentService.class);
        userService = mock(UserService.class);
        doctorScheduleService = mock(DoctorScheduleService.class);
        confirmationService = mock(ConfirmationService.class);
        tool = new PrepareDispatchAppointmentTool(appointmentService, userService,
                doctorScheduleService, confirmationService);

        context = new ToolContext();
        context.setUserId(2L);
        context.setConversationId(10L);
        context.setRole("COMMUNITY_ADMIN");

        time = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusDays(1).withNano(0);
        appointment = new AppointmentVO();
        appointment.setId(20L);
        appointment.setAppointmentNo("APT202501010020");
        appointment.setElderlyName("张大爷");
        appointment.setAppointmentTime(time);
        appointment.setStatus(Appointment.Status.PENDING_DISPATCH.getCode());
        appointment.setStatusLabel("待派单");
        when(appointmentService.getDetail(20L)).thenReturn(appointment);

        SysUser doctor = new SysUser();
        doctor.setId(3L);
        doctor.setRealName("李医生");
        doctor.setRole("DOCTOR");
        doctor.setStatus(1);
        when(userService.getById(3L)).thenReturn(doctor);

        DoctorSchedule schedule = new DoctorSchedule();
        schedule.setDoctorId(3L);
        schedule.setScheduleDate(time.toLocalDate());
        schedule.setStartTime(time.toLocalTime().minusHours(1));
        schedule.setEndTime(time.toLocalTime().plusHours(1));
        schedule.setMaxAppointments(5);
        schedule.setBookedCount(1);
        when(doctorScheduleService.findAvailableSchedule(3L, time)).thenReturn(schedule);

        when(confirmationService.createPending(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    PendingConfirmation pending = new PendingConfirmation();
                    pending.setConfirmationId("cid-dispatch");
                    pending.setAction(invocation.getArgument(2));
                    pending.setTitle(invocation.getArgument(7));
                    pending.setSummary(invocation.getArgument(6));
                    pending.setExpiresAt("2099-01-01 00:00:00");
                    return pending;
                });
    }

    private Map<String, Object> args() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("appointmentId", 20L);
        args.put("doctorId", 3L);
        return args;
    }

    @Test
    @DisplayName("非管理员调用派单准备工具被拒绝")
    void shouldRejectNonAdmin() {
        context.setRole("ELDER");
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("无权"));
        verify(appointmentService, never()).getDetail(any());
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("待派单预约可以准备派单")
    void shouldPrepareDispatchForPendingAppointment() {
        Object result = tool.execute(context, args());
        Map<?, ?> map = (Map<?, ?>) result;
        assertEquals("cid-dispatch", map.get("confirmationId"));
        assertEquals(ConfirmationService.ACTION_DISPATCH_APPOINTMENT, map.get("action"));
        assertEquals("确认派单", map.get("title"));
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(confirmationService).createPending(eq(2L), eq(10L),
                eq(ConfirmationService.ACTION_DISPATCH_APPOINTMENT), eq(20L), any(),
                payloadCaptor.capture(), any(), eq("确认派单"));
        assertEquals(3L, payloadCaptor.getValue().get("doctorId"));
    }

    @Test
    @DisplayName("已派单预约可以准备改派")
    void shouldPrepareReassignForDispatchedAppointment() {
        appointment.setStatus(Appointment.Status.DISPATCHED.getCode());
        appointment.setStatusLabel("已派单");
        appointment.setDoctorName("王医生");
        Object result = tool.execute(context, args());
        Map<?, ?> map = (Map<?, ?>) result;
        assertEquals(ConfirmationService.ACTION_DISPATCH_APPOINTMENT, map.get("action"));
        assertEquals("确认改派", map.get("title"));
    }

    @Test
    @DisplayName("禁用医生不能派单")
    void shouldRejectDisabledDoctor() {
        SysUser doctor = userService.getById(3L);
        doctor.setStatus(0);
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("禁用"));
    }

    @Test
    @DisplayName("医生没有可用排班时拒绝")
    void shouldRejectWhenNoSchedule() {
        when(doctorScheduleService.findAvailableSchedule(3L, time)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("排班"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("已接单等状态不允许派单")
    void shouldRejectNonDispatchableStatus() {
        appointment.setStatus(Appointment.Status.ACCEPTED.getCode());
        appointment.setStatusLabel("已接单");
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("不允许派单"));
    }
}
