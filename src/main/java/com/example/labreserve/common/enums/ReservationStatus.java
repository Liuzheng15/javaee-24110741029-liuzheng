package com.example.labreserve.common.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * 预约状态机。所有状态转移都必须经过 canTransitTo，禁止在代码里直接 set 状态。
 */
public enum ReservationStatus {

    PENDING("待审批"),
    APPROVED("已通过"),
    REJECTED("已驳回"),
    CANCELLED("已取消"),
    COMPLETED("已完成");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 终态不可逆 */
    private static final Set<ReservationStatus> TERMINAL =
            EnumSet.of(REJECTED, CANCELLED, COMPLETED);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    /** 是否占用时段（PENDING 提交即占位，见 ADR-02） */
    public boolean occupies() {
        return this == PENDING || this == APPROVED;
    }

    public boolean canTransitTo(ReservationStatus target) {
        if (target == null || this.isTerminal()) {
            return false;
        }
        return switch (this) {
            case PENDING -> target == APPROVED || target == REJECTED || target == CANCELLED;
            case APPROVED -> target == CANCELLED || target == COMPLETED;
            default -> false;
        };
    }
}
