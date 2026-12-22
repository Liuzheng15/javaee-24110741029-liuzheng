package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.common.enums.ReservationStatus;
import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.dto.ReservationCreateDTO;
import com.example.labreserve.entity.Lab;
import com.example.labreserve.entity.LabSlot;
import com.example.labreserve.entity.Reservation;
import com.example.labreserve.mapper.LabMapper;
import com.example.labreserve.mapper.ReservationMapper;
import com.example.labreserve.mapper.SysUserMapper;
import com.example.labreserve.service.AuditService;
import com.example.labreserve.service.LabService;
import com.example.labreserve.service.SlotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 关键业务规则的单元测试。
 * 时间用固定 Clock（ADR-09），所以"未来时间""取消时限"这类规则可以稳定复现，不靠手工点页面。
 * 固定时间：2026-12-30 10:00（Asia/Shanghai）。
 */
@ExtendWith(MockitoExtension.class)
class ReservationServiceImplTest {

    @Mock
    private ReservationMapper reservationMapper;
    @Mock
    private LabMapper labMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private LabService labService;
    @Mock
    private SlotService slotService;
    @Mock
    private AuditService auditService;

    private ReservationServiceImpl service;
    private LoginUser student;

    private static final LocalDate FUTURE = LocalDate.of(2026, 12, 31);

    @BeforeEach
    void setUp() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-30T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
        service = new ReservationServiceImpl(reservationMapper, labMapper, userMapper,
                labService, slotService, auditService, fixed);
        student = new LoginUser(1L, "stu001", "李同学", RoleEnum.STUDENT);
    }

    private Lab lab(int capacity, boolean autoApprove) {
        Lab lab = new Lab();
        lab.setId(3L);
        lab.setName("计算机基础实验室");
        lab.setCapacity(capacity);
        lab.setAutoApprove(autoApprove ? 1 : 0);
        lab.setStatus(1);
        lab.setOwnerId(2L);
        return lab;
    }

    private LabSlot slot(String start, String end, int capacity) {
        LabSlot slot = new LabSlot();
        slot.setId(10L);
        slot.setLabId(3L);
        slot.setStartTime(LocalTime.parse(start));
        slot.setEndTime(LocalTime.parse(end));
        slot.setCapacity(capacity);
        slot.setStatus(1);
        return slot;
    }

    private ReservationCreateDTO dto(LocalDate date, int people) {
        ReservationCreateDTO dto = new ReservationCreateDTO();
        dto.setLabId(3L);
        dto.setSlotId(10L);
        dto.setReserveDate(date.toString());
        dto.setPurpose("单元测试");
        dto.setPeopleCount(people);
        return dto;
    }

    @Test
    void createRejectsPastTime() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(LocalDate.of(2026, 12, 29), 5), student));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createRejectsWhenPeopleExceedCapacity() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(FUTURE, 41), student));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createRejectsWhenSameLabSlotTaken() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(FUTURE, 5), student));
        assertEquals(409, ex.getCode());
    }

    @Test
    void createRejectsOverlappingReservationOfSameStudent() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);

        Reservation existing = new Reservation();
        existing.setStartTime(LocalTime.parse("09:30"));
        existing.setEndTime(LocalTime.parse("10:30"));
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(List.of(existing));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(FUTURE, 5), student));
        assertEquals(409, ex.getCode());
    }

    @Test
    void createAutoApprovedWhenLabAllows() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, true));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(Collections.emptyList());

        service.create(dto(FUTURE, 5), student);

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationMapper).insert(captor.capture());
        assertEquals(ReservationStatus.APPROVED.name(), captor.getValue().getStatus());
        assertEquals(1, captor.getValue().getActiveFlag());
    }

    @Test
    void createPendingWhenApprovalRequired() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(Collections.emptyList());

        service.create(dto(FUTURE, 5), student);

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationMapper).insert(captor.capture());
        assertEquals(ReservationStatus.PENDING.name(), captor.getValue().getStatus());
    }

    private Reservation reservationOf(long ownerUserId, String status, String date, String start) {
        Reservation r = new Reservation();
        r.setId(100L);
        r.setUserId(ownerUserId);
        r.setLabId(3L);
        r.setStatus(status);
        r.setReserveDate(LocalDate.parse(date));
        r.setStartTime(LocalTime.parse(start));
        r.setEndTime(LocalTime.parse(start).plusHours(1));
        r.setActiveFlag(1);
        return r;
    }

    @Test
    void cancelRejectsOtherUsersReservation() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(99L, "APPROVED", "2026-12-31", "09:00"));
        BizException ex = assertThrows(BizException.class, () -> service.cancel(100L, student));
        assertEquals(403, ex.getCode());
    }

    @Test
    void cancelRejectsWithinTwoHoursBeforeStart() {
        // 固定 now = 2026-12-30 10:00，预约 11:00 开始，距开始只有 1 小时
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "APPROVED", "2026-12-30", "11:00"));
        BizException ex = assertThrows(BizException.class, () -> service.cancel(100L, student));
        assertEquals(400, ex.getCode());
    }

    @Test
    void cancelReleasesSlotWhenAllowed() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "APPROVED", "2026-12-31", "09:00"));
        when(reservationMapper.cancel(100L, "APPROVED")).thenReturn(1);
        service.cancel(100L, student);
        verify(reservationMapper).cancel(100L, "APPROVED");
    }

    @Test
    void cancelRejectsTerminalState() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "CANCELLED", "2026-12-31", "09:00"));
        BizException ex = assertThrows(BizException.class, () -> service.cancel(100L, student));
        assertEquals(409, ex.getCode());
    }

    @Test
    void approveRejectsWhenStatusNotPending() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "APPROVED", "2026-12-31", "09:00"));
        LoginUser admin = new LoginUser(9L, "admin", "管理员", RoleEnum.ADMIN);
        BizException ex = assertThrows(BizException.class, () -> service.approve(100L, admin));
        assertEquals(409, ex.getCode());
    }

    @Test
    void approveRejectsWhenConcurrentUpdateHappened() {
        // 影响行数为 0 = 别人已经改过状态，这就是并发审批的防线
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "PENDING", "2026-12-31", "09:00"));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.updateApproval(anyLong(), anyString(), anyString(), any(), anyLong(), any()))
                .thenReturn(0);
        LoginUser admin = new LoginUser(9L, "admin", "管理员", RoleEnum.ADMIN);
        BizException ex = assertThrows(BizException.class, () -> service.approve(100L, admin));
        assertEquals(409, ex.getCode());
    }

    @Test
    void rejectRequiresReason() {
        LoginUser admin = new LoginUser(9L, "admin", "管理员", RoleEnum.ADMIN);
        BizException ex = assertThrows(BizException.class, () -> service.reject(100L, "  ", admin));
        assertEquals(400, ex.getCode());
    }

    @Test
    void teacherCannotApproveOtherLabsReservation() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "PENDING", "2026-12-31", "09:00"));
        lenient().doThrow(new BizException(403, "只能操作本人负责的实验室"))
                .when(labService).checkScope(eq(3L), any());
        LoginUser teacher = new LoginUser(2L, "teacher01", "张老师", RoleEnum.TEACHER);
        BizException ex = assertThrows(BizException.class, () -> service.approve(100L, teacher));
        assertEquals(403, ex.getCode());
    }

    // ==================== 评审整改补充用例 ====================

    /**
     * 并发窗口的兜底：预检查没查到冲突，但 insert 被唯一索引拦下 —— 必须转成 409。
     * 这条验证的是"先查后插只是友好提示，唯一索引才是最终防线"。
     */
    @Test
    void createReturns409WhenUniqueIndexRejects() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("09:00", "10:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(Collections.emptyList());
        doThrow(new DuplicateKeyException("uk_lab_slot"))
                .when(reservationMapper).insert(any(Reservation.class));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(FUTURE, 5), student));
        assertEquals(409, ex.getCode());
    }

    /** 边界：now(10:00) + 31 分钟 = 10:31，严格大于 now+30，允许 */
    @Test
    void createAllowsWhenStartIsJustOver30MinutesAway() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("10:31", "11:31", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(Collections.emptyList());

        service.create(dto(LocalDate.of(2026, 12, 30), 5), student);

        verify(reservationMapper).insert(any(Reservation.class));
    }

    /** 边界：恰好 now+30 分钟（10:30）不算"未来"，拒绝 */
    @Test
    void createRejectsWhenStartIsExactly30MinutesAway() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("10:30", "11:30", 40));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(LocalDate.of(2026, 12, 30), 5), student));
        assertEquals(400, ex.getCode());
    }

    /** 边界：now+29 分钟（10:29）不足提前量，拒绝 */
    @Test
    void createRejectsWhenStartIs29MinutesAway() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("10:29", "11:29", 40));

        BizException ex = assertThrows(BizException.class,
                () -> service.create(dto(LocalDate.of(2026, 12, 30), 5), student));
        assertEquals(400, ex.getCode());
    }

    /** 审批成功路径：影响行数 1，且写入审计 */
    @Test
    void approveSucceedsAndWritesAudit() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "PENDING", "2026-12-31", "09:00"));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(reservationMapper.updateApproval(eq(100L), eq("PENDING"), eq("APPROVED"),
                eq(1), anyLong(), isNull())).thenReturn(1);
        LoginUser admin = new LoginUser(9L, "admin", "管理员", RoleEnum.ADMIN);

        service.approve(100L, admin);

        verify(reservationMapper).updateApproval(eq(100L), eq("PENDING"), eq("APPROVED"),
                eq(1), eq(9L), isNull());
        verify(auditService).record(eq(admin), eq("APPROVE"), eq("RESERVATION"), eq(100L), anyString());
    }

    /** 驳回成功路径：activeFlag 传 NULL 释放槽位，并写审计 */
    @Test
    void rejectSucceedsAndReleasesSlot() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "PENDING", "2026-12-31", "09:00"));
        when(reservationMapper.updateApproval(eq(100L), eq("PENDING"), eq("REJECTED"),
                isNull(), anyLong(), eq("设备维护"))).thenReturn(1);
        LoginUser admin = new LoginUser(9L, "admin", "管理员", RoleEnum.ADMIN);

        service.reject(100L, "设备维护", admin);

        verify(reservationMapper).updateApproval(eq(100L), eq("PENDING"), eq("REJECTED"),
                isNull(), eq(9L), eq("设备维护"));
        verify(auditService).record(eq(admin), eq("REJECT"), eq("RESERVATION"), eq(100L), anyString());
    }

    /** 边界：now(10:00)、12:00 开始，恰好 2 小时，允许取消 */
    @Test
    void cancelAllowsExactlyTwoHoursBeforeStart() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "APPROVED", "2026-12-30", "12:00"));
        when(reservationMapper.cancel(100L, "APPROVED")).thenReturn(1);

        service.cancel(100L, student);

        verify(reservationMapper).cancel(100L, "APPROVED");
    }

    /** 边界：11:59 开始（距开始 1h59m），拒绝 */
    @Test
    void cancelRejectsOneMinuteInsideDeadline() {
        when(reservationMapper.selectById(100L))
                .thenReturn(reservationOf(1L, "APPROVED", "2026-12-30", "11:59"));

        BizException ex = assertThrows(BizException.class, () -> service.cancel(100L, student));
        assertEquals(400, ex.getCode());
    }

    /** 同日相邻时段不算重叠：已约 09:00-10:00，再约 10:00-11:00 应允许 */
    @Test
    void createAllowsAdjacentSlotForSameStudent() {
        when(labService.getEnabled(3L)).thenReturn(lab(40, false));
        when(slotService.getOpenSlot(eq(3L), eq(10L), any())).thenReturn(slot("10:00", "11:00", 40));
        when(reservationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        Reservation existing = new Reservation();
        existing.setStartTime(LocalTime.parse("09:00"));
        existing.setEndTime(LocalTime.parse("10:00"));
        when(reservationMapper.selectList(any(Wrapper.class))).thenReturn(List.of(existing));

        service.create(dto(FUTURE, 5), student);

        verify(reservationMapper).insert(any(Reservation.class));
    }
}
