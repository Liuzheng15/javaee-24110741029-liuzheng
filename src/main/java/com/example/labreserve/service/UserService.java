package com.example.labreserve.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.vo.UserVO;

public interface UserService {

    Page<UserVO> page(String role, String keyword, long page, long size);

    /** 新建账号（含教师/管理员分配）。注册页只能注册学生，教师来源在这里。 */
    void createUser(String username, String password, String realName, String role, LoginUser operator);

    void changeStatus(Long id, Integer status, LoginUser operator);

    void resetPassword(Long id, String newPassword);
}
