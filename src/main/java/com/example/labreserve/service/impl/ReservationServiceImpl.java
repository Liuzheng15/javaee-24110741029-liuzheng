package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.common.enums.ReservationStatus;
import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.dto.ReservationCreateDTO;
import com.example.labreserve.entity.Lab;
import com.example.labreserve.entity.LabSlot;
import com.example.labreserve.entity.Reservation;
import com.example.labreserve.entity.SysUser;
import com.example.labreserve.mapper.LabMapper;
import com.example.labreserve.mapper.ReservationMapper;
import com.example.labreserve.mapper.SysUserMapper;
import com.example.labreserve.service.AuditService;
import com.example.labreserve.service.LabService;
import com.example.labreserve.service.ReservationService;
import com.example.labreserve.service.SlotService;
import com.example.labreserve.vo.ReservationVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ReservationServiceImpl implements ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationServiceImpl.class);

    /** BR-02：只能预约未来，且至少提前 30 分钟 */
    private static final int MIN_ADVANCE_MINUTES = 30;
    /** BR-06：开始前 2 小时内不可自行取消 */
    private static final int CANCEL_DEADLINE_HOURS = 2;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReservationMapper reservationMapper;
    private final LabMapper labMapper;
    private final SysUserMapper userMapper;
    private final LabService labService;
    private final SlotService slotService;
    private final AuditService auditService;
    private final Clock clock;

    public ReservationServiceImpl(ReservationMapper reservationMapper, LabMapper labMapper,
                                  SysUserMapper userMapper, LabService labService,
                                  SlotService slotService, AuditService auditService, Clock clock) {
        this.reservationMapper = reservationMapper;
        this.labMapper = labMapper;
        this.userMapper = userMapper;
        this.labService = labService;
        this.slotService = slotService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(ReservationCreateDTO dto, LoginUser operator) {
        // 校验顺序固定，决定了用户先看到哪条提示
        Lab lab = labService.getEnabled(dto.getLabId());
        LocalDate date = LocalDate.parse(dto.getReserveDate());
        LabSlot slot = slotService.getOpenSlot(dto.getLabId(), dto.getSlotId(), date);

        LocalDateTime startDateTime = date.atTime(slot.getStartTime());
        LocalDateTime now = LocalDateTime.now(clock);
        if (!startDateTime.isAfter(now.plusMinutes(MIN_ADVANCE_MINUTES))) {
            throw new BizException(400, "只能预约未来时段，且至少提前 " + MIN_ADVANCE_MINUTES + " 分钟");
        }

        int capacity = Math.min(lab.getCapacity(), slot.getCapacity());
        if (dto.getPeopleCount() > capacity) {
            throw new BizException(400, "使用人数不能超过该时段容量 " + capacity + " 人");
        }

        // 冲突预检：只为了给友好提示，真正的防线是 uk_lab_slot 唯一索引
        Long labConflict = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getLabId, dto.getLabId())
                .eq(Reservation::getReserveDate, date)
                .eq(Reservation::getStartTime, slot.getStartTime())
                .eq(Reservation::getActiveFlag, 1));
        if (labConflict != null && labConflict > 0) {
            throw new BizException(409, "该时段已被占用，请刷新后重选");
        }

        // BR-09：同一学生同一时段跨实验室也禁止。唯一索引防"起点相同"，
        // 这里再做区间重叠校验，覆盖不同实验室时段边界不一致的情况
        List<Reservation> mine = reservationMapper.selectList(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, operator.getId())
                .eq(Reservation::getReserveDate, date)
                .eq(Reservation::getActiveFlag, 1));
        for (Reservation r : mine) {
            if (slot.getStartTime().isBefore(r.getEndTime()) && r.getStartTime().isBefore(slot.getEndTime())) {
                throw new BizException(409, "该时段你已有预约（" + r.getStartTime() + "-" + r.getEndTime() + "），不能重复预约");
            }
        }

        Reservation reservation = new Reservation();
        reservation.setUserId(operator.getId());
        reservation.setLabId(lab.getId());
        reservation.setSlotId(slot.getId());
        reservation.setReserveDate(date);
        reservation.setStartTime(slot.getStartTime());
        reservation.setEndTime(slot.getEndTime());
        reservation.setPurpose(dto.getPurpose().trim());
        reservation.setPeopleCount(dto.getPeopleCount());
        // BR-12：免审批实验室直接通过；提交即占位，PENDING 也占槽位
        boolean autoApprove = lab.getAutoApprove() != null && lab.getAutoApprove() == 1;
        reservation.setStatus(autoApprove ? ReservationStatus.APPROVED.name() : ReservationStatus.PENDING.name());
        reservation.setActiveFlag(1);

        try {
            reservationMapper.insert(reservation);
        } catch (DuplicateKeyException e) {
            // 必须抛出让事务回滚；吞掉异常会导致事务正常提交（ADR-08）
            throw new BizException(409, "该时段刚被占用，请刷新后重选");
        }

        auditService.record(operator, autoApprove ? "AUTO_APPROVED" : "CREATE", "RESERVATION",
                reservation.getId(), lab.getName() + " " + date + " " + slot.getStartTime());
        log.info("预约创建成功: id={} user={} lab={} {}", reservation.getId(), operator.getUsername(),
                lab.getId(), reservation.getStatus());
    }

    @Override
    public Page<ReservationVO> myPage(LoginUser operator, String status, long page, long size) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Reservation::getUserId, operator.getId());
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(Reservation::getStatus, status.trim());
        }
        wrapper.orderByDesc(Reservation::getId);
        Page<Reservation> result = reservationMapper.selectPage(new Page<>(page, size), wrapper);
        return toVOPage(result);
    }

    @Override
    public ReservationVO detail(Long id, LoginUser operator) {
        Reservation r = getOr404(id);
        if (!r.getUserId().equals(operator.getId())) {
            // 不是本人：只有本室负责教师或管理员能看
            checkManageScope(r, operator);
        }
        return toVOPage(new Page<Reservation>().setRecords(Collections.singletonList(r)))
                .getRecords().get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id, LoginUser operator) {
        Reservation r = getOr404(id);
        // 行级权限：本人才能取消，改 URL 里的 id 也过不了这一关
        if (!r.getUserId().equals(operator.getId())) {
            throw new BizException(403, "只能取消自己的预约");
        }
        ReservationStatus status = ReservationStatus.valueOf(r.getStatus());
        if (status != ReservationStatus.PENDING && status != ReservationStatus.APPROVED) {
            throw new BizException(409, "当前状态不允许取消");
        }
        LocalDateTime start = r.getReserveDate().atTime(r.getStartTime());
        LocalDateTime deadline = start.minusHours(CANCEL_DEADLINE_HOURS);
        if (LocalDateTime.now(clock).isAfter(deadline)) {
            throw new BizException(400, "开始前 " + CANCEL_DEADLINE_HOURS + " 小时内不可自行取消，请联系管理员");
        }

        int rows = reservationMapper.cancel(id, r.getStatus());
        if (rows == 0) {
            throw new BizException(409, "状态已变更，请刷新后重试");
        }
        auditService.record(operator, "CANCEL", "RESERVATION", id, r.getStatus() + "→CANCELLED");
    }

    @Override
    public Page<ReservationVO> pageForManager(LoginUser operator, Long labId, String date,
                                              String status, String keyword, long page, long size) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        if (operator.getRole() == RoleEnum.TEACHER) {
            // 教师数据范围：强制限定到本人负责的实验室，不信任前端传的 labId
            List<Long> scope = labService.listByOwner(operator.getId())
                    .stream().map(Lab::getId).toList();
            if (scope.isEmpty()) {
                return new Page<>(page, size, 0);
            }
            if (labId != null && !scope.contains(labId)) {
                throw new BizException(403, "只能查看本人负责的实验室");
            }
            wrapper.in(Reservation::getLabId, scope);
        }
        if (labId != null) {
            wrapper.eq(Reservation::getLabId, labId);
        }
        if (date != null && !date.trim().isEmpty()) {
            wrapper.eq(Reservation::getReserveDate, LocalDate.parse(date.trim()));
        }
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(Reservation::getStatus, status.trim());
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like(Reservation::getPurpose, keyword.trim());
        }
        // 待审批按提交先后处理；其它按最新在前
        if ("PENDING".equals(status)) {
            wrapper.orderByAsc(Reservation::getId);
        } else {
            wrapper.orderByDesc(Reservation::getId);
        }
        return toVOPage(reservationMapper.selectPage(new Page<>(page, size), wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, LoginUser operator) {
        Reservation r = getOr404(id);
        checkManageScope(r, operator);
        if (!ReservationStatus.PENDING.name().equals(r.getStatus())) {
            throw new BizException(409, "该预约不是待审批状态");
        }
        // 提交即占位使"审批时撞时段"理论上不会发生，这里保留防御性兜底
        Long conflict = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getLabId, r.getLabId())
                .eq(Reservation::getReserveDate, r.getReserveDate())
                .eq(Reservation::getStartTime, r.getStartTime())
                .eq(Reservation::getActiveFlag, 1)
                .ne(Reservation::getId, id));
        if (conflict != null && conflict > 0) {
            throw new BizException(409, "该时段已被占用，无法通过");
        }

        int rows = reservationMapper.updateApproval(id, ReservationStatus.PENDING.name(),
                ReservationStatus.APPROVED.name(), 1, operator.getId(), null);
        if (rows == 0) {
            // 两个浏览器同时点通过，只有一个能成功
            throw new BizException(409, "状态已变更，请刷新后重试");
        }
        auditService.record(operator, "APPROVE", "RESERVATION", id, "PENDING→APPROVED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, String reason, LoginUser operator) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new BizException(400, "驳回原因必填");
        }
        if (reason.trim().length() > 200) {
            throw new BizException(400, "驳回原因最长 200 字");
        }
        Reservation r = getOr404(id);
        checkManageScope(r, operator);

        int rows = reservationMapper.updateApproval(id, ReservationStatus.PENDING.name(),
                ReservationStatus.REJECTED.name(), null, operator.getId(), reason.trim());
        if (rows == 0) {
            throw new BizException(409, "状态已变更，请刷新后重试");
        }
        // active_flag 置 NULL，时段立刻释放，别人可以再约
        auditService.record(operator, "REJECT", "RESERVATION", id, "PENDING→REJECTED：" + reason.trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceCancel(Long id, String reason, LoginUser operator) {
        Reservation r = getOr404(id);
        checkManageScope(r, operator);
        ReservationStatus status = ReservationStatus.valueOf(r.getStatus());
        if (status.isTerminal()) {
            throw new BizException(409, "该预约已是终态，不能再取消");
        }
        int rows = reservationMapper.cancel(id, r.getStatus());
        if (rows == 0) {
            throw new BizException(409, "状态已变更，请刷新后重试");
        }
        auditService.record(operator, "FORCE_CANCEL", "RESERVATION", id,
                r.getStatus() + "→CANCELLED" + (reason == null ? "" : "：" + reason));
    }

    private Reservation getOr404(Long id) {
        Reservation r = reservationMapper.selectById(id);
        if (r == null) {
            throw new BizException(404, "预约不存在");
        }
        return r;
    }

    /** 管理侧数据范围：管理员放行，教师必须是该预约所属实验室的负责人 */
    private void checkManageScope(Reservation r, LoginUser operator) {
        if (operator.getRole() == RoleEnum.ADMIN) {
            return;
        }
        if (operator.getRole() == RoleEnum.TEACHER) {
            labService.checkScope(r.getLabId(), operator);
            return;
        }
        throw new BizException(403, "无权访问该预约");
    }

    private Page<ReservationVO> toVOPage(Page<Reservation> source) {
        List<Reservation> records = source.getRecords();
        Set<Long> labIds = records.stream().map(Reservation::getLabId).collect(Collectors.toSet());
        Set<Long> userIds = records.stream().map(Reservation::getUserId).collect(Collectors.toSet());

        Map<Long, String> labNames = labIds.isEmpty() ? new HashMap<>() :
                labMapper.selectBatchIds(labIds).stream()
                        .collect(Collectors.toMap(Lab::getId, Lab::getName));
        Map<Long, String> userNames = userIds.isEmpty() ? new HashMap<>() :
                userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName));

        LocalDateTime now = LocalDateTime.now(clock);
        Page<ReservationVO> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setRecords(records.stream().map(r -> toVO(r, labNames, userNames, now)).toList());
        return target;
    }

    private ReservationVO toVO(Reservation r, Map<Long, String> labNames,
                               Map<Long, String> userNames, LocalDateTime now) {
        ReservationVO vo = new ReservationVO();
        vo.setId(r.getId());
        vo.setLabId(r.getLabId());
        vo.setLabName(labNames.getOrDefault(r.getLabId(), "实验室" + r.getLabId()));
        vo.setReserveDate(r.getReserveDate().toString());
        vo.setStartTime(r.getStartTime().format(TIME_FMT));
        vo.setEndTime(r.getEndTime().format(TIME_FMT));
        vo.setPurpose(r.getPurpose());
        vo.setPeopleCount(r.getPeopleCount());
        vo.setStatus(r.getStatus());
        vo.setStatusLabel(ReservationStatus.valueOf(r.getStatus()).getLabel());
        vo.setRejectReason(r.getRejectReason());
        vo.setApplicantName(userNames.getOrDefault(r.getUserId(), "用户" + r.getUserId()));
        vo.setCreateTime(r.getCreateTime() == null ? "" : r.getCreateTime().format(DATETIME_FMT));

        ReservationStatus status = ReservationStatus.valueOf(r.getStatus());
        boolean active = status == ReservationStatus.PENDING || status == ReservationStatus.APPROVED;
        LocalDateTime deadline = r.getReserveDate().atTime(r.getStartTime()).minusHours(CANCEL_DEADLINE_HOURS);
        boolean beforeDeadline = !now.isAfter(deadline);
        vo.setCanCancel(active && beforeDeadline);
        if (active && !beforeDeadline) {
            vo.setCancelHint("距开始不足 " + CANCEL_DEADLINE_HOURS + " 小时，需联系管理员取消");
        }
        return vo;
    }
}
