package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.vo.AppointmentVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * prepareModifyAppointment 工具测试。
 */
class PrepareModifyAppointmentToolTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private AppointmentService appointmentService;
    private ExamPackageService examPackageService;
    private SlotAvailabilityService slotAvailabilityService;
    private ConfirmationService confirmationService;
    private PrepareModifyAppointmentTool tool;
    private ToolContext context;
    private LocalDateTime originalTime;

    @BeforeEach
    void setUp() {
        appointmentService = mock(AppointmentService.class);
        examPackageService = mock(ExamPackageService.class);
        slotAvailabilityService = mock(SlotAvailabilityService.class);
        confirmationService = mock(ConfirmationService.class);
        tool = new PrepareModifyAppointmentTool(appointmentService, examPackageService,
                slotAvailabilityService, confirmationService);
        context = new ToolContext();
        context.setUserId(4L);
        context.setConversationId(10L);
        context.setRole("ELDER");
        originalTime = LocalDateTime.now(ZONE).plusDays(1).withNano(0);

        ExamPackage newPkg = new ExamPackage();
        newPkg.setId(2L);
        newPkg.setPackageName("慢病管理套餐");
        newPkg.setStatus(1);
        when(examPackageService.getById(2L)).thenReturn(newPkg);
        when(slotAvailabilityService.hasAvailableSlot(any())).thenReturn(true);

        when(confirmationService.createPending(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    PendingConfirmation pending = new PendingConfirmation();
                    pending.setConfirmationId("cid-modify");
                    pending.setAction(invocation.getArgument(2));
                    pending.setTitle(invocation.getArgument(7));
                    pending.setSummary(invocation.getArgument(6));
                    pending.setExpiresAt("2099-01-01 00:00:00");
                    return pending;
                });
    }

    private AppointmentVO original(int status) {
        AppointmentVO vo = new AppointmentVO();
        vo.setId(100L);
        vo.setAppointmentNo("APT202501010100");
        vo.setElderlyId(1L);
        vo.setElderlyName("张大爷");
        vo.setPackageId(1L);
        vo.setPackageName("老年人基础体检套餐");
        vo.setAppointmentTime(originalTime);
        vo.setAddress("原地址");
        vo.setContactName("原联系人");
        vo.setContactPhone("13800000004");
        vo.setRemark("原备注");
        vo.setStatus(status);
        vo.setStatusLabel(status == 0 ? "待派单" : "已派单");
        return vo;
    }

    private Map<String, Object> args() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("appointmentId", 100L);
        return args;
    }

    @Test
    @DisplayName("合并原字段生成完整 DTO，并展示变更前后")
    void shouldMergeOriginalFieldsWhenOnlyPartialFieldsProvided() {
        when(appointmentService.getDetail(100L)).thenReturn(original(0));
        Map<String, Object> args = args();
        args.put("packageId", 2L);
        args.put("appointmentTime", LocalDateTime.now(ZONE).plusDays(2).withNano(0).format(FMT));
        args.put("address", "新地址");

        Object result = tool.execute(context, args);

        Map<?, ?> resultMap = (Map<?, ?>) result;
        assertEquals("cid-modify", resultMap.get("confirmationId"));
        assertEquals(ConfirmationService.ACTION_MODIFY_APPOINTMENT, resultMap.get("action"));
        ArgumentCaptor<AppointmentDTO> dtoCaptor = ArgumentCaptor.forClass(AppointmentDTO.class);
        ArgumentCaptor<Map<String, Object>> summaryCaptor = ArgumentCaptor.forClass(Map.class);
        verify(confirmationService).createPending(eq(4L), eq(10L),
                eq(ConfirmationService.ACTION_MODIFY_APPOINTMENT), eq(100L), dtoCaptor.capture(),
                any(), summaryCaptor.capture(), eq("确认修改预约"));

        AppointmentDTO dto = dtoCaptor.getValue();
        assertNotNull(dto);
        assertEquals(100L, dto.getId());
        assertEquals(1L, dto.getElderlyId());
        assertEquals(2L, dto.getPackageId());
        assertEquals("新地址", dto.getAddress());
        assertEquals("原联系人", dto.getContactName());
        assertEquals("13800000004", dto.getContactPhone());
        assertEquals("原备注", dto.getRemark());
        assertTrue(dto.getAppointmentTime().isAfter(LocalDateTime.now(ZONE)));

        Map<String, Object> summary = summaryCaptor.getValue();
        List<?> changes = (List<?>) summary.get("changes");
        assertEquals(3, changes.size());
    }

    @Test
    @DisplayName("没有检测到修改内容时拒绝")
    void shouldRejectWhenNoChanges() {
        when(appointmentService.getDetail(100L)).thenReturn(original(0));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("没有检测到需要修改的内容"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("已派单预约不能修改")
    void shouldRejectNonPendingAppointment() {
        when(appointmentService.getDetail(100L)).thenReturn(original(1));
        Map<String, Object> args = args();
        args.put("address", "新地址");
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("只有待派单"));
    }

    @Test
    @DisplayName("他人预约被归属校验拒绝")
    void shouldRejectOtherUsersAppointment() {
        when(appointmentService.getDetail(100L))
                .thenThrow(new BusinessException(ResultCode.FORBIDDEN, "无权查看该预约单"));
        Map<String, Object> args = args();
        args.put("address", "新地址");
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("无权查看"));
    }

    @Test
    @DisplayName("修改时间没有可用时段时拒绝")
    void shouldRejectWhenNoAvailableSlot() {
        when(appointmentService.getDetail(100L)).thenReturn(original(0));
        when(slotAvailabilityService.hasAvailableSlot(any())).thenReturn(false);
        Map<String, Object> args = args();
        args.put("appointmentTime", LocalDateTime.now(ZONE).plusDays(2).withNano(0).format(FMT));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("暂无可上门医护排班"));
    }

    @Test
    @DisplayName("修改时间早于当前时间时拒绝")
    void shouldRejectPastTime() {
        when(appointmentService.getDetail(100L)).thenReturn(original(0));
        Map<String, Object> args = args();
        args.put("appointmentTime", LocalDateTime.now(ZONE).minusDays(1).withNano(0).format(FMT));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("晚于当前时间"));
    }

    @Test
    @DisplayName("目标套餐已停用时拒绝")
    void shouldRejectDisabledPackage() {
        when(appointmentService.getDetail(100L)).thenReturn(original(0));
        ExamPackage disabled = new ExamPackage();
        disabled.setId(3L);
        disabled.setPackageName("停用套餐");
        disabled.setStatus(0);
        when(examPackageService.getById(3L)).thenReturn(disabled);
        Map<String, Object> args = args();
        args.put("packageId", 3L);
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args));
        assertTrue(ex.getMessage().contains("停用"));
    }
}
