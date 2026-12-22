package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.vo.AppointmentVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * prepareCancelAppointment 工具测试。
 */
class PrepareCancelAppointmentToolTest {

    private AppointmentService appointmentService;
    private ConfirmationService confirmationService;
    private PrepareCancelAppointmentTool tool;
    private ToolContext context;

    @BeforeEach
    void setUp() {
        appointmentService = mock(AppointmentService.class);
        confirmationService = mock(ConfirmationService.class);
        tool = new PrepareCancelAppointmentTool(appointmentService, confirmationService);
        context = new ToolContext();
        context.setUserId(4L);
        context.setConversationId(10L);
        context.setRole("ELDER");
    }

    private AppointmentVO vo(int status) {
        AppointmentVO vo = new AppointmentVO();
        vo.setId(100L);
        vo.setAppointmentNo("APT202501010100");
        vo.setElderlyName("张大爷");
        vo.setPackageName("老年人基础体检套餐");
        vo.setAppointmentTime(LocalDateTime.now().plusDays(1));
        vo.setStatus(status);
        vo.setStatusLabel(status == 0 ? "待派单" : status == 1 ? "已派单" : status == 4 ? "已完成" : "已取消");
        return vo;
    }

    private Map<String, Object> args() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("appointmentId", 100L);
        args.put("reason", "时间不合适");
        return args;
    }

    private void stubPending() {
        when(confirmationService.createPending(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    PendingConfirmation pending = new PendingConfirmation();
                    pending.setConfirmationId("cid-cancel");
                    pending.setAction(invocation.getArgument(2));
                    pending.setTitle(invocation.getArgument(7));
                    pending.setSummary(invocation.getArgument(6));
                    pending.setExpiresAt("2099-01-01 00:00:00");
                    return pending;
                });
    }

    @Test
    @DisplayName("本人待派单预约可以生成取消待确认动作")
    void shouldPrepareCancelForPendingOwnAppointment() {
        when(appointmentService.getDetail(100L)).thenReturn(vo(0));
        stubPending();

        Object result = tool.execute(context, args());

        assertTrue(result instanceof Map);
        Map<?, ?> map = (Map<?, ?>) result;
        assertEquals("cid-cancel", map.get("confirmationId"));
        assertEquals(ConfirmationService.ACTION_CANCEL_APPOINTMENT, map.get("action"));
        verify(confirmationService).createPending(eq(4L), eq(10L),
                eq(ConfirmationService.ACTION_CANCEL_APPOINTMENT), eq(100L), isNull(),
                any(), any(), eq("确认取消预约"));
    }

    @Test
    @DisplayName("已派单预约不能自行取消")
    void shouldRejectDispatchedAppointment() {
        when(appointmentService.getDetail(100L)).thenReturn(vo(1));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("联系社区管理员"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("已完成预约不能重复取消")
    void shouldRejectFinishedAppointment() {
        when(appointmentService.getDetail(100L)).thenReturn(vo(4));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("已结束或已取消"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("他人预约被归属校验拒绝")
    void shouldRejectOtherUsersAppointment() {
        when(appointmentService.getDetail(100L))
                .thenThrow(new BusinessException(ResultCode.FORBIDDEN, "无权查看该预约单"));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("无权查看"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }
}
