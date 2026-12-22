package com.example.labreserve.bootstrap;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.entity.SysUser;
import com.example.labreserve.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 首次启动时补一个管理员和一个教师账号。
 * 为什么不在 schema.sql 里写死密码哈希：仓库里不该出现手写的 BCrypt 串（写错就无法登录），
 * 由程序用 PasswordEncoder 现场生成，保证和运行期的加密算法一致。
 * 只在表为空时执行，不会覆盖已有数据。
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long count = userMapper.selectCount(new LambdaQueryWrapper<>());
        if (count != null && count > 0) {
            return;
        }
        create("admin", "123456", "系统管理员", RoleEnum.ADMIN);
        create("teacher01", "123456", "张老师", RoleEnum.TEACHER);
        log.warn("已初始化默认账号：admin/123456（管理员）、teacher01/123456（教师），请及时修改密码");
    }

    private void create(String username, String rawPassword, String realName, RoleEnum role) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRealName(realName);
        user.setRole(role.name());
        user.setStatus(1);
        userMapper.insert(user);
    }
}
