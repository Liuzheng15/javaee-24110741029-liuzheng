package com.example.labreserve.service;

import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.ChangePasswordDTO;
import com.example.labreserve.dto.LoginDTO;
import com.example.labreserve.dto.RegisterDTO;

/**
 * 认证相关业务。
 */
public interface AuthService {

    /**
     * 校验账号密码，返回登录快照（不创建 Session，Session 由 Controller 处理）。
     */
    LoginUser login(LoginDTO dto);

    /**
     * 注册学生账号。
     */
    void register(RegisterDTO dto);

    /**
     * 修改密码。校验原密码，成功后该用户的其它会话仍然有效（教学项目不做强制下线）。
     */
    void changePassword(Long userId, ChangePasswordDTO dto);
}
