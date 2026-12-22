package com.example.labreserve.common.enums;

/**
 * 角色枚举。
 * 角色在数据库中是 sys_user.role 的单值列（见 docs/02-architecture.md ADR-04）。
 */
public enum RoleEnum {

    STUDENT("学生"),
    TEACHER("教师"),
    ADMIN("管理员");

    private final String label;

    RoleEnum(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RoleEnum of(String code) {
        for (RoleEnum role : values()) {
            if (role.name().equalsIgnoreCase(code)) {
                return role;
            }
        }
        throw new IllegalArgumentException("未知的角色: " + code);
    }

    /**
     * 当前角色是否在允许列表中。
     */
    public boolean in(RoleEnum... allowed) {
        for (RoleEnum role : allowed) {
            if (this == role) {
                return true;
            }
        }
        return false;
    }

    /**
     * 登录后各角色落地页。
     */
    public String getHomePath() {
        return switch (this) {
            case ADMIN -> "/admin/home";
            case TEACHER -> "/teacher/home";
            case STUDENT -> "/student/home";
        };
    }
}
