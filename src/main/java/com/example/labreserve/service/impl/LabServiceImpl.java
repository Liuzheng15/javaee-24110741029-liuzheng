package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.dto.LabSaveDTO;
import com.example.labreserve.entity.Lab;
import com.example.labreserve.entity.SysUser;
import com.example.labreserve.mapper.LabMapper;
import com.example.labreserve.mapper.SysUserMapper;
import com.example.labreserve.service.LabService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class LabServiceImpl implements LabService {

    private static final Logger log = LoggerFactory.getLogger(LabServiceImpl.class);

    private final LabMapper labMapper;
    private final SysUserMapper userMapper;

    public LabServiceImpl(LabMapper labMapper, SysUserMapper userMapper) {
        this.labMapper = labMapper;
        this.userMapper = userMapper;
    }

    @Override
    public List<Lab> listEnabled() {
        return labMapper.selectList(new LambdaQueryWrapper<Lab>()
                .eq(Lab::getStatus, 1)
                .orderByAsc(Lab::getId));
    }

    @Override
    public Lab getEnabled(Long id) {
        Lab lab = labMapper.selectById(id);
        if (lab == null || lab.getStatus() == null || lab.getStatus() != 1) {
            throw new BizException(404, "实验室不存在或已停用");
        }
        return lab;
    }

    @Override
    public Lab getById(Long id) {
        Lab lab = labMapper.selectById(id);
        if (lab == null) {
            throw new BizException(404, "实验室不存在");
        }
        return lab;
    }

    @Override
    public Page<Lab> pageForAdmin(String keyword, long page, long size) {
        LambdaQueryWrapper<Lab> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Lab::getName, kw).or().like(Lab::getLocation, kw));
        }
        wrapper.orderByDesc(Lab::getId);
        return labMapper.selectPage(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(LabSaveDTO dto) {
        if (dto.getOwnerId() != null) {
            SysUser owner = userMapper.selectById(dto.getOwnerId());
            if (owner == null || !RoleEnum.TEACHER.name().equals(owner.getRole())) {
                throw new BizException(400, "负责人必须是已存在的教师账号");
            }
        }

        Lab lab = dto.getId() == null ? new Lab() : getById(dto.getId());
        lab.setName(dto.getName().trim());
        lab.setLocation(dto.getLocation() == null ? "" : dto.getLocation().trim());
        lab.setCapacity(dto.getCapacity());
        lab.setOwnerId(dto.getOwnerId());
        lab.setAutoApprove(dto.getAutoApprove() != null && dto.getAutoApprove() == 1 ? 1 : 0);
        lab.setDescription(dto.getDescription());
        if (dto.getId() == null) {
            lab.setStatus(1);
            labMapper.insert(lab);
        } else {
            labMapper.updateById(lab);
        }
        log.info("保存实验室: id={} name={}", lab.getId(), lab.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "非法的状态值");
        }
        getById(id);
        labMapper.update(null, new LambdaUpdateWrapper<Lab>()
                .eq(Lab::getId, id)
                .set(Lab::getStatus, status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        // 存在预约记录的实验室不允许物理删除，避免历史数据失联；引导改为停用
        Long used = labMapper.selectReservationCount(id);
        if (used != null && used > 0) {
            throw new BizException(409, "该实验室已有预约记录，不能删除，请改为停用");
        }
        labMapper.deleteById(id);
        log.info("删除实验室: id={}", id);
    }

    @Override
    public List<Lab> listByOwner(Long ownerId) {
        return labMapper.selectList(new LambdaQueryWrapper<Lab>()
                .eq(Lab::getOwnerId, ownerId)
                .orderByAsc(Lab::getId));
    }

    @Override
    public void checkScope(Long labId, LoginUser operator) {
        Lab lab = getById(labId);
        if (operator.getRole() == RoleEnum.ADMIN) {
            return;
        }
        if (operator.getRole() == RoleEnum.TEACHER) {
            if (lab.getOwnerId() != null && lab.getOwnerId().equals(operator.getId())) {
                return;
            }
            throw new BizException(403, "只能操作本人负责的实验室");
        }
        throw new BizException(403, "无权访问该资源");
    }

    @Override
    public List<com.example.labreserve.vo.OptionVO> listTeacherOptions() {
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getRole, RoleEnum.TEACHER.name())
                        .orderByAsc(SysUser::getId))
                .stream()
                .map(u -> new com.example.labreserve.vo.OptionVO(u.getId(), u.getRealName() + "（" + u.getUsername() + "）"))
                .toList();
    }

    @Override
    public java.util.Map<Long, String> teacherNameMap() {
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getRole, RoleEnum.TEACHER.name()))
                .stream()
                .collect(java.util.stream.Collectors.toMap(SysUser::getId, SysUser::getRealName));
    }
}
