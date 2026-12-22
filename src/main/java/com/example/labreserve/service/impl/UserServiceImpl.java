package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.entity.SysUser;
import com.example.labreserve.mapper.SysUserMapper;
import com.example.labreserve.service.AuditService;
import com.example.labreserve.service.UserService;
import com.example.labreserve.vo.UserVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;

@Service
public class UserServiceImpl implements UserService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserServiceImpl(SysUserMapper userMapper, PasswordEncoder passwordEncoder, AuditService auditService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Override
    public Page<UserVO> page(String role, String keyword, long page, long size) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (role != null && !role.trim().isEmpty()) {
            wrapper.eq(SysUser::getRole, role.trim());
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw).or().like(SysUser::getRealName, kw));
        }
        wrapper.orderByDesc(SysUser::getId);

        Page<SysUser> source = userMapper.selectPage(new Page<>(page, size), wrapper);
        Page<UserVO> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setRecords(source.getRecords().stream().map(this::toVO).toList());
        return target;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createUser(String username, String password, String realName, String role, LoginUser operator) {
        if (username == null || !username.matches("^[A-Za-z0-9_]{3,32}$")) {
            throw new BizException(400, "用户名为 3-32 位字母、数字或下划线");
        }
        if (password == null || password.length() < 6 || password.length() > 32) {
            throw new BizException(400, "密码长度为 6-32 位");
        }
        if (realName == null || realName.trim().isEmpty()) {
            throw new BizException(400, "请输入姓名");
        }
        RoleEnum roleEnum;
        try {
            roleEnum = RoleEnum.of(role);
        } catch (IllegalArgumentException e) {
            throw new BizException(400, "角色不合法");
        }

        SysUser user = new SysUser();
        user.setUsername(username.trim());
        user.setPassword(passwordEncoder.encode(password));
        user.setRealName(realName.trim());
        user.setRole(roleEnum.name());
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "用户名已被占用");
        }
        auditService.record(operator, "USER_CREATE", "USER", user.getId(), username + " / " + roleEnum.getLabel());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status, LoginUser operator) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "非法的状态值");
        }
        if (id.equals(operator.getId())) {
            throw new BizException(400, "不能禁用当前登录的账号");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status));
        auditService.record(operator, "USER_STATUS", "USER", id, user.getUsername() + " → " + (status == 1 ? "启用" : "禁用"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, String newPassword) {
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 32) {
            throw new BizException(400, "新密码长度为 6-32 位");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getPassword, passwordEncoder.encode(newPassword)));
    }

    private UserVO toVO(SysUser u) {
        UserVO vo = new UserVO();
        vo.setId(u.getId());
        vo.setUsername(u.getUsername());
        vo.setRealName(u.getRealName());
        vo.setRole(u.getRole());
        vo.setRoleLabel(RoleEnum.of(u.getRole()).getLabel());
        vo.setPhone(u.getPhone());
        vo.setStatus(u.getStatus());
        vo.setCreateTime(u.getCreateTime() == null ? "" : u.getCreateTime().format(FMT));
        return vo;
    }
}
