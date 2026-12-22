package com.example.labreserve.service;

import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.SlotGenerateDTO;
import com.example.labreserve.dto.SlotSaveDTO;
import com.example.labreserve.entity.LabSlot;
import com.example.labreserve.vo.SlotView;

import java.time.LocalDate;
import java.util.List;

public interface SlotService {

    List<LabSlot> listByLab(Long labId);

    /** 新增时段。教师只能配自己负责的实验室（checkScope）。 */
    void addSlot(Long labId, SlotSaveDTO dto, LoginUser operator);

    /** 一键生成，返回实际生成条数（重叠的跳过） */
    int generate(Long labId, SlotGenerateDTO dto, LoginUser operator);

    /** 已产生预约的时段不允许物理删除，改为停用 */
    void deleteSlot(Long labId, Long slotId, LoginUser operator);

    /** 某日占用表 */
    List<SlotView> occupancy(Long labId, LocalDate date);

    /** 取一个"当日可约"的时段；不存在/不属于该室/当日不开放/停用则抛 400 */
    LabSlot getOpenSlot(Long labId, Long slotId, LocalDate date);
}
