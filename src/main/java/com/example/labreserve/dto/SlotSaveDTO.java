package com.example.labreserve.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 新增单个开放时段。
 */
public class SlotSaveDTO {

    @NotNull(message = "请选择星期")
    @Min(value = 1, message = "星期取值 1-7")
    @Max(value = 7, message = "星期取值 1-7")
    private Integer dayOfWeek;

    @NotNull(message = "请输入开始时间")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式为 HH:mm")
    private String startTime;

    @NotNull(message = "请输入结束时间")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式为 HH:mm")
    private String endTime;

    @NotNull(message = "请输入容量")
    @Min(value = 1, message = "容量至少为 1")
    private Integer capacity;

    public Integer getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(Integer dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }
}
