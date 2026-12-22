package com.example.labreserve.common.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 状态机规则：合法转移放行，终态一律不可逆。
 */
class ReservationStatusTest {

    @Test
    void pendingCanBeApprovedRejectedOrCancelled() {
        assertTrue(ReservationStatus.PENDING.canTransitTo(ReservationStatus.APPROVED));
        assertTrue(ReservationStatus.PENDING.canTransitTo(ReservationStatus.REJECTED));
        assertTrue(ReservationStatus.PENDING.canTransitTo(ReservationStatus.CANCELLED));
    }

    @Test
    void approvedCanBeCancelledOrCompleted() {
        assertTrue(ReservationStatus.APPROVED.canTransitTo(ReservationStatus.CANCELLED));
        assertTrue(ReservationStatus.APPROVED.canTransitTo(ReservationStatus.COMPLETED));
        assertFalse(ReservationStatus.APPROVED.canTransitTo(ReservationStatus.REJECTED));
        assertFalse(ReservationStatus.APPROVED.canTransitTo(ReservationStatus.PENDING));
    }

    @Test
    void terminalStatesAreIrreversible() {
        for (ReservationStatus terminal : new ReservationStatus[]{
                ReservationStatus.REJECTED, ReservationStatus.CANCELLED, ReservationStatus.COMPLETED}) {
            for (ReservationStatus target : ReservationStatus.values()) {
                assertFalse(terminal.canTransitTo(target), terminal + " 不应能转到 " + target);
            }
        }
    }

    @Test
    void onlyPendingAndApprovedOccupySlot() {
        assertTrue(ReservationStatus.PENDING.occupies());
        assertTrue(ReservationStatus.APPROVED.occupies());
        assertFalse(ReservationStatus.CANCELLED.occupies());
        assertFalse(ReservationStatus.REJECTED.occupies());
        assertFalse(ReservationStatus.COMPLETED.occupies());
    }

    /** 待审批不能直接跳到已完成：必须经过审批通过 */
    @Test
    void pendingCannotJumpToCompleted() {
        assertFalse(ReservationStatus.PENDING.canTransitTo(ReservationStatus.COMPLETED));
    }
}
