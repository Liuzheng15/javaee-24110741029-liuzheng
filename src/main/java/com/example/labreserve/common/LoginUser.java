package com.example.labreserve.common;

import com.example.labreserve.common.enums.RoleEnum;

import java.io.Serializable;

/**
 * 放在 Session 里的登录用户快照。
 * 只保留页面需要的字段，绝不包含密码。
 */
public class LoginUser implements Serializable {

    /** Session 中使用的 key，页面上用 ${session.LOGIN_USER} 取 */
    public static final String SESSION_KEY = "LOGIN_USER";

    private static final long serialVersionUID = 1L;

    private Long id;
    private String username;
    private String realName;
    private RoleEnum role;

    public LoginUser() {
    }

    public LoginUser(Long id, String username, String realName, RoleEnum role) {
        this.id = id;
        this.username = username;
        this.realName = realName;
        this.role = role;
    }

    public String getRoleLabel() {
        return role == null ? "" : role.getLabel();
    }

    public boolean isAdmin() {
        return RoleEnum.ADMIN == role;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public RoleEnum getRole() {
        return role;
    }

    public void setRole(RoleEnum role) {
        this.role = role;
    }
}
