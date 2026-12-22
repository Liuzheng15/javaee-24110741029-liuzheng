package com.example.labreserve.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * 一键生成时段：默认周一至周五 08:00-22:00 每小时一节。
 */
public class SlotGenerateDTO {

    @NotEmpty(message = "请选择至少一个星期")
    private List<Integer> daysOfWeek;

    @NotNull(message = "请输入开始时间")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式为 HH:mm")
    private String begin;

    @NotNull(message = "请输入结束时间")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式为 HH:mm")
    private String end;

    @NotNull(message = "请输入每节时长")
    @Min(value = 30, message = "每节至少 30 分钟")
    @Max(value = 240, message = "每节最长 240 分钟")
    private Integer stepMinutes = 60;

    @NotNull(message = "请输入容量")
    @Min(value = 1, message = "容量至少为 1")
    private Integer capacity;

    public List<Integer> getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(List<Integer> daysOfWeek) {
        this.daysOfWeek = daysOfWeek;
    }

    public String getBegin() {
        return begin;
    }

    public void setBegin(String begin) {
        this.begin = begin;
    }

    public String getEnd() {
        return end;
    }

    public void setEnd(String end) {
        this.end = end;
    }

    public Integer getStepMinutes() {
        return stepMinutes;
    }

    public void setStepMinutes(Integer stepMinutes) {
        this.stepMinutes = stepMinutes;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }
}
