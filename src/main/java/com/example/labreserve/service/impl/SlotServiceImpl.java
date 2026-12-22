package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.SlotGenerateDTO;
import com.example.labreserve.dto.SlotSaveDTO;
import com.example.labreserve.entity.Lab;
import com.example.labreserve.entity.LabSlot;
import com.example.labreserve.entity.Reservation;
import com.example.labreserve.mapper.LabSlotMapper;
import com.example.labreserve.mapper.ReservationMapper;
import com.example.labreserve.service.LabService;
import com.example.labreserve.service.SlotService;
import com.example.labreserve.vo.SlotView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class SlotServiceImpl implements SlotService {

    private static final Logger log = LoggerFactory.getLogger(SlotServiceImpl.class);

    /** 与预约规则保持一致：距开始不足 30 分钟的时段视为不可约 */
    public static final int MIN_ADVANCE_MINUTES = 30;

    private final LabSlotMapper slotMapper;
    private final ReservationMapper reservationMapper;
    private final LabService labService;
    private final Clock clock;

    public SlotServiceImpl(LabSlotMapper slotMapper, ReservationMapper reservationMapper,
                           LabService labService, Clock clock) {
        this.slotMapper = slotMapper;
        this.reservationMapper = reservationMapper;
        this.labService = labService;
        this.clock = clock;
    }

    @Override
    public List<LabSlot> listByLab(Long labId) {
        return slotMapper.selectList(new LambdaQueryWrapper<LabSlot>()
                .eq(LabSlot::getLabId, labId)
                .orderByAsc(LabSlot::getDayOfWeek)
                .orderByAsc(LabSlot::getStartTime));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addSlot(Long labId, SlotSaveDTO dto, LoginUser operator) {
        Lab lab = labService.getById(labId);
        labService.checkScope(labId, operator);

        LocalTime start = LocalTime.parse(dto.getStartTime());
        LocalTime end = LocalTime.parse(dto.getEndTime());
        checkBasic(lab, start, end, dto.getCapacity());
        checkOverlap(labId, dto.getDayOfWeek(), start, end);

        LabSlot slot = new LabSlot();
        slot.setLabId(labId);
        slot.setDayOfWeek(dto.getDayOfWeek());
        slot.setStartTime(start);
        slot.setEndTime(end);
        slot.setCapacity(dto.getCapacity());
        slot.setStatus(1);
        slotMapper.insert(slot);
        log.info("新增时段: lab={} day={} {}-{}", labId, dto.getDayOfWeek(), start, end);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int generate(Long labId, SlotGenerateDTO dto, LoginUser operator) {
        Lab lab = labService.getById(labId);
        labService.checkScope(labId, operator);

        LocalTime begin = LocalTime.parse(dto.getBegin());
        LocalTime end = LocalTime.parse(dto.getEnd());
        checkBasic(lab, begin, end, dto.getCapacity());

        int created = 0;
        for (Integer day : dto.getDaysOfWeek()) {
            if (day == null || day < 1 || day > 7) {
                throw new BizException(400, "星期取值必须在 1-7 之间");
            }
            LocalTime cursor = begin;
            while (cursor.plusMinutes(dto.getStepMinutes()).compareTo(end) <= 0) {
                LocalTime slotStart = cursor;
                LocalTime slotEnd = cursor.plusMinutes(dto.getStepMinutes());
                if (!overlaps(labId, day, slotStart, slotEnd)) {
                    LabSlot slot = new LabSlot();
                    slot.setLabId(labId);
                    slot.setDayOfWeek(day);
                    slot.setStartTime(slotStart);
                    slot.setEndTime(slotEnd);
                    slot.setCapacity(dto.getCapacity());
                    slot.setStatus(1);
                    slotMapper.insert(slot);
                    created++;
                }
                cursor = slotEnd;
            }
        }
        log.info("批量生成时段: lab={} 共 {} 条", labId, created);
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSlot(Long labId, Long slotId, LoginUser operator) {
        labService.checkScope(labId, operator);
        LabSlot slot = slotMapper.selectById(slotId);
        if (slot == null || !labId.equals(slot.getLabId())) {
            throw new BizException(404, "时段不存在");
        }
        Long used = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getSlotId, slotId));
        if (used != null && used > 0) {
            // 有历史预约就不物理删除，否则历史记录的 slot_id 会变成悬空引用
            slotMapper.update(null, new LambdaUpdateWrapper<LabSlot>()
                    .eq(LabSlot::getId, slotId)
                    .set(LabSlot::getStatus, 0));
            log.info("时段 {} 已有预约，改为停用", slotId);
        } else {
            slotMapper.deleteById(slotId);
        }
    }

    @Override
    public List<SlotView> occupancy(Long labId, LocalDate date) {
        labService.getEnabled(labId);
        List<LabSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<LabSlot>()
                .eq(LabSlot::getLabId, labId)
                .eq(LabSlot::getDayOfWeek, date.getDayOfWeek().getValue())
                .orderByAsc(LabSlot::getStartTime));

        // 该日所有占用中的预约（PENDING 也算占用）
        Set<LocalTime> taken = new HashSet<>();
        reservationMapper.selectList(new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getLabId, labId)
                        .eq(Reservation::getReserveDate, date)
                        .eq(Reservation::getActiveFlag, 1))
                .forEach(r -> taken.add(r.getStartTime()));

        LocalDateTime now = LocalDateTime.now(clock);
        return slots.stream().map(slot -> {
            String start = slot.getStartTime().toString();
            String end = slot.getEndTime().toString();
            if (slot.getStatus() == null || slot.getStatus() != 1) {
                return new SlotView(slot.getId(), start, end, slot.getCapacity(), "CLOSED", "未开放", false);
            }
            LocalDateTime startDateTime = date.atTime(slot.getStartTime());
            if (!startDateTime.isAfter(now.plusMinutes(MIN_ADVANCE_MINUTES))) {
                return new SlotView(slot.getId(), start, end, slot.getCapacity(), "EXPIRED", "已过可约时间", false);
            }
            if (taken.contains(slot.getStartTime())) {
                return new SlotView(slot.getId(), start, end, slot.getCapacity(), "TAKEN", "已占用", false);
            }
            return new SlotView(slot.getId(), start, end, slot.getCapacity(), "FREE", "可预约", true);
        }).toList();
    }

    @Override
    public LabSlot getOpenSlot(Long labId, Long slotId, LocalDate date) {
        LabSlot slot = slotMapper.selectById(slotId);
        if (slot == null || !labId.equals(slot.getLabId())) {
            throw new BizException(400, "时段不存在或不属于该实验室");
        }
        if (slot.getStatus() == null || slot.getStatus() != 1) {
            throw new BizException(400, "该时段未开放预约");
        }
        if (!slot.getDayOfWeek().equals(date.getDayOfWeek().getValue())) {
            throw new BizException(400, "该时段在所选日期不开放");
        }
        return slot;
    }

    private void checkBasic(Lab lab, LocalTime start, LocalTime end, Integer capacity) {
        if (!start.isBefore(end)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        if (capacity == null || capacity < 1 || capacity > lab.getCapacity()) {
            throw new BizException(400, "时段容量应在 1 到 " + lab.getCapacity() + " 之间");
        }
    }

    private void checkOverlap(Long labId, Integer dayOfWeek, LocalTime start, LocalTime end) {
        if (overlaps(labId, dayOfWeek, start, end)) {
            throw new BizException(400, "该时段与已有时段重叠，请调整起止时间");
        }
    }

    /**
     * 区间重叠判断（BR-13）：newStart < existingEnd && existingStart < newEnd。
     * 唯一索引防不了区间重叠，所以这里用服务层校验。
     */
    private boolean overlaps(Long labId, Integer dayOfWeek, LocalTime start, LocalTime end) {
        List<LabSlot> existing = slotMapper.selectList(new LambdaQueryWrapper<LabSlot>()
                .eq(LabSlot::getLabId, labId)
                .eq(LabSlot::getDayOfWeek, dayOfWeek)
                .eq(LabSlot::getStatus, 1));
        for (LabSlot slot : existing) {
            if (start.isBefore(slot.getEndTime()) && slot.getStartTime().isBefore(end)) {
                return true;
            }
        }
        return false;
    }
}
