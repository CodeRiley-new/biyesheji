package com.example.elderhealthexam.assistant.confirm;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.vo.AppointmentVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ConfirmationService 两阶段确认单元测试（使用内存令牌存储替身）。
 */
class ConfirmationServiceTest {

    private InMemoryTokenStore tokenStore;
    private ConfirmationService confirmationService;
    private AppointmentService appointmentService;
    private ExamPackageService examPackageService;
    private SlotAvailabilityService slotAvailabilityService;
    private UserService userService;
    private DoctorScheduleService doctorScheduleService;

    @BeforeEach
    void setUp() {
        tokenStore = new InMemoryTokenStore();
        appointmentService = mock(AppointmentService.class);
        examPackageService = mock(ExamPackageService.class);
        slotAvailabilityService = mock(SlotAvailabilityService.class);
        userService = mock(UserService.class);
        doctorScheduleService = mock(DoctorScheduleService.class);

        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        AssistantProperties properties = new AssistantProperties();
        confirmationService = new ConfirmationService(tokenStore, objectMapper, properties,
                appointmentService, examPackageService, slotAvailabilityService,
                userService, doctorScheduleService);

        when(slotAvailabilityService.hasAvailableSlot(any(LocalDateTime.class))).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login(Long userId, String role) {
        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername("user" + userId);
        user.setRole(role);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private AppointmentDTO buildDto() {
        AppointmentDTO dto = new AppointmentDTO();
        dto.setElderlyId(1L);
        dto.setPackageId(1L);
        dto.setAppointmentTime(LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusDays(1).withNano(0));
        dto.setAddress("幸福社区 3 号楼 201 室");
        dto.setContactName("张大爷");
        dto.setContactPhone("13800000004");
        return dto;
    }

    private PendingConfirmation createCreatePending(Long userId) {
        return confirmationService.createPending(userId, 10L,
                ConfirmationService.ACTION_CREATE_APPOINTMENT, null, buildDto(),
                Map.of(), Map.of("elderlyName", "张大爷", "packageName", "老年人基础体检套餐"), "确认预约");
    }

    @Test
    @DisplayName("同一 confirmationId 第二次确认返回失效，且不会重复创建预约")
    void shouldRejectSecondConfirmation() {
        login(4L, "ELDER");
        PendingConfirmation pending = createCreatePending(4L);
        String confirmationId = pending.getConfirmationId();

        when(appointmentService.createAppointment(any(AppointmentDTO.class))).thenReturn(20L);
        Appointment appointment = new Appointment();
        appointment.setId(20L);
        appointment.setAppointmentNo("APT202501010020");
        when(appointmentService.getById(20L)).thenReturn(appointment);
        ExamPackage pkg = new ExamPackage();
        pkg.setPackageName("老年人基础体检套餐");
        when(examPackageService.getById(1L)).thenReturn(pkg);

        Map<String, Object> first = confirmationService.confirm(confirmationId);
        assertEquals(20L, first.get("appointmentId"));
        assertEquals("APT202501010020", first.get("appointmentNo"));
        verify(appointmentService, times(1)).createAppointment(any(AppointmentDTO.class));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> confirmationService.confirm(confirmationId));
        assertTrue(ex.getMessage().contains("确认已失效"));
        verify(appointmentService, times(1)).createAppointment(any(AppointmentDTO.class));
    }

    @Test
    @DisplayName("用户 B 不能消费用户 A 的令牌，A 之后仍可成功确认")
    void shouldIsolateTokenByUser() {
        login(4L, "ELDER");
        PendingConfirmation pending = createCreatePending(4L);
        String confirmationId = pending.getConfirmationId();

        when(appointmentService.createAppointment(any(AppointmentDTO.class))).thenReturn(20L);
        Appointment appointment = new Appointment();
        appointment.setId(20L);
        appointment.setAppointmentNo("APT202501010020");
        when(appointmentService.getById(20L)).thenReturn(appointment);
        ExamPackage pkg = new ExamPackage();
        pkg.setPackageName("老年人基础体检套餐");
        when(examPackageService.getById(1L)).thenReturn(pkg);

        // 用户 B 使用同一个 confirmationId 确认：key 不同，取不到令牌，也不会删除 A 的令牌
        login(99L, "ELDER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> confirmationService.confirm(confirmationId));
        assertTrue(ex.getMessage().contains("确认已失效"));
        verify(appointmentService, never()).createAppointment(any(AppointmentDTO.class));

        // 用户 A 仍可以成功确认
        login(4L, "ELDER");
        Map<String, Object> result = confirmationService.confirm(confirmationId);
        assertEquals(20L, result.get("appointmentId"));
        verify(appointmentService, times(1)).createAppointment(any(AppointmentDTO.class));

        // A 第二次确认失败
        BusinessException second = assertThrows(BusinessException.class,
                () -> confirmationService.confirm(confirmationId));
        assertTrue(second.getMessage().contains("确认已失效"));
    }

    @Test
    @DisplayName("角色与动作不匹配时拒绝执行")
    void shouldRejectRoleActionMismatch() {
        login(4L, "ELDER");
        PendingConfirmation pending = confirmationService.createPending(4L, 10L,
                ConfirmationService.ACTION_CANCEL_APPOINTMENT, 100L, null,
                Map.of("reason", "测试"), Map.of("appointmentNo", "APT1"), "确认取消预约");

        // 同一用户切换到管理员角色后尝试执行老人动作
        login(4L, "COMMUNITY_ADMIN");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> confirmationService.confirm(pending.getConfirmationId()));
        assertTrue(ex.getMessage().contains("无权"));
        verify(appointmentService, never()).cancelAppointment(any(), any());
    }

    @Test
    @DisplayName("管理员确认派单时调用 AppointmentService.dispatch")
    void shouldExecuteDispatchForAdmin() {
        login(1L, "SYS_ADMIN");
        LocalDateTime time = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusDays(1).withNano(0);
        AppointmentVO vo = new AppointmentVO();
        vo.setId(20L);
        vo.setAppointmentNo("APT202501010020");
        vo.setElderlyName("张大爷");
        vo.setAppointmentTime(time);
        vo.setStatus(Appointment.Status.PENDING_DISPATCH.getCode());
        vo.setStatusLabel("待派单");
        when(appointmentService.getDetail(20L)).thenReturn(vo);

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
        when(doctorScheduleService.findAvailableSchedule(3L, time)).thenReturn(schedule);

        Appointment after = new Appointment();
        after.setId(20L);
        after.setAppointmentNo("APT202501010020");
        when(appointmentService.getById(20L)).thenReturn(after);

        PendingConfirmation pending = confirmationService.createPending(1L, 10L,
                ConfirmationService.ACTION_DISPATCH_APPOINTMENT, 20L, null,
                Map.of("doctorId", 3L), Map.of("appointmentNo", "APT202501010020"), "确认派单");

        Map<String, Object> result = confirmationService.confirm(pending.getConfirmationId());
        assertEquals("派单成功", result.get("message"));
        verify(appointmentService, times(1)).dispatch(20L, 3L);
    }

    /**
     * 内存令牌存储替身：take 使用 remove 实现原子取出并删除语义。
     */
    private static class InMemoryTokenStore implements ConfirmationTokenStore {
        private final Map<String, String> store = new ConcurrentHashMap<>();

        @Override
        public void store(String key, String value, java.time.Duration ttl) {
            store.put(key, value);
        }

        @Override
        public String take(String key) {
            return store.remove(key);
        }
    }
}
