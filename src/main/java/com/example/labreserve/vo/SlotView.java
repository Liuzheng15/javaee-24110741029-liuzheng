package com.example.labreserve.vo;

/**
 * 占用表的一行。只暴露占用状态，不包含预约人、用途、人数等他人信息。
 */
public class SlotView {

    private Long slotId;
    private String startTime;
    private String endTime;
    private Integer capacity;
    /** FREE / TAKEN / EXPIRED / CLOSED */
    private String state;
    private String stateLabel;
    private boolean reservable;

    public SlotView() {
    }

    public SlotView(Long slotId, String startTime, String endTime, Integer capacity,
                    String state, String stateLabel, boolean reservable) {
        this.slotId = slotId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.capacity = capacity;
        this.state = state;
        this.stateLabel = stateLabel;
        this.reservable = reservable;
    }

    public Long getSlotId() {
        return slotId;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public String getState() {
        return state;
    }

    public String getStateLabel() {
        return stateLabel;
    }

    public boolean isReservable() {
        return reservable;
    }
}
