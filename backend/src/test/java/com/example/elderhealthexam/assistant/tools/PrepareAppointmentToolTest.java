package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.ElderlyService;
import com.example.elderhealthexam.service.ExamPackageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * prepareAppointment 工具校验逻辑单元测试。
 */
class PrepareAppointmentToolTest {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private ElderlyService elderlyService;
    private ExamPackageService examPackageService;
    private AppointmentService appointmentService;
    private SlotAvailabilityService slotAvailabilityService;
    private ConfirmationService confirmationService;
    private PrepareAppointmentTool tool;

    private Elderly elderly;
    private ExamPackage pkg;
    private ToolContext context;

    @BeforeEach
    void setUp() {
        elderlyService = mock(ElderlyService.class);
        examPackageService = mock(ExamPackageService.class);
        appointmentService = mock(AppointmentService.class);
        slotAvailabilityService = mock(SlotAvailabilityService.class);
        confirmationService = mock(ConfirmationService.class);
        tool = new PrepareAppointmentTool(elderlyService, examPackageService, appointmentService,
                slotAvailabilityService, confirmationService);

        elderly = new Elderly();
        elderly.setId(1L);
        elderly.setUserId(4L);
        elderly.setName("张大爷");
        elderly.setPhone("13800000004");
        elderly.setAddress("幸福社区 3 号楼 201 室");
        when(elderlyService.getById(1L)).thenReturn(elderly);

        pkg = new ExamPackage();
        pkg.setId(1L);
        pkg.setPackageName("老年人基础体检套餐");
        pkg.setPrice(new BigDecimal("199.00"));
        pkg.setStatus(1);
        when(examPackageService.getById(1L)).thenReturn(pkg);

        when(appointmentService.count(any())).thenReturn(0L);
        when(slotAvailabilityService.hasAvailableSlot(any())).thenReturn(true);

        context = new ToolContext();
        context.setUserId(4L);
        context.setConversationId(10L);
        context.setRole("ELDER");
    }

    private Map<String, Object> args(String timeText) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("elderlyId", 1L);
        args.put("packageId", 1L);
        args.put("appointmentTime", timeText);
        return args;
    }

    private String futureTime() {
        return LocalDateTime.now(ZONE).plusDays(1).withNano(0).format(FMT);
    }

    @Test
    @DisplayName("套餐停用时拒绝生成待确认预约")
    void shouldRejectDisabledPackage() {
        pkg.setStatus(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tool.execute(context, args(futureTime())));

        assertTrue(ex.getMessage().contains("停用"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("预约时间早于当前时间时拒绝")
    void shouldRejectPastAppointmentTime() {
        String past = LocalDateTime.now(ZONE).minusDays(1).withNano(0).format(FMT);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tool.execute(context, args(past)));

        assertTrue(ex.getMessage().contains("晚于当前时间"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("同一老人同一时间已有未完成预约时拒绝")
    void shouldRejectTimeConflictAppointment() {
        when(appointmentService.count(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tool.execute(context, args(futureTime())));

        assertTrue(ex.getMessage().contains("未完成的预约"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("该时间没有可用上门排班时拒绝")
    void shouldRejectWhenNoAvailableSlot() {
        when(slotAvailabilityService.hasAvailableSlot(any())).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tool.execute(context, args(futureTime())));

        assertTrue(ex.getMessage().contains("暂无可上门医护排班"));
        verify(confirmationService, never()).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("校验通过时生成待确认令牌并补齐联系人信息")
    void shouldCreatePendingConfirmation() {
        PendingConfirmation pending = new PendingConfirmation();
        pending.setConfirmationId("cid-1");
        pending.setAction(ConfirmationService.ACTION_CREATE_APPOINTMENT);
        pending.setSummary(Map.of("elderlyName", "张大爷"));
        pending.setExpiresAt("2099-01-01 00:00:00");
        when(confirmationService.createPending(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(pending);

        Map<String, Object> args = args(futureTime());
        Object result = tool.execute(context, args);

        assertTrue(result instanceof Map);
        Map<?, ?> resultMap = (Map<?, ?>) result;
        assertEquals("cid-1", resultMap.get("confirmationId"));
        assertEquals(ConfirmationService.ACTION_CREATE_APPOINTMENT, resultMap.get("action"));
        verify(confirmationService).createPending(any(), any(), any(), any(), any(), any(), any(), any());
    }
}
