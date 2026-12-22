package com.example.labreserve.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 创建预约表单。
 */
public class ReservationCreateDTO {

    @NotNull(message = "请选择实验室")
    private Long labId;

    @NotNull(message = "请选择时段")
    private Long slotId;

    @NotBlank(message = "请选择日期")
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "日期格式为 yyyy-MM-dd")
    private String reserveDate;

    @NotBlank(message = "请填写使用用途")
    @Size(max = 100, message = "用途最长 100 个字符")
    private String purpose;

    @NotNull(message = "请填写使用人数")
    @Min(value = 1, message = "使用人数至少为 1")
    @Max(value = 500, message = "使用人数超出合理范围")
    private Integer peopleCount;

    public Long getLabId() {
        return labId;
    }

    public void setLabId(Long labId) {
        this.labId = labId;
    }

    public Long getSlotId() {
        return slotId;
    }

    public void setSlotId(Long slotId) {
        this.slotId = slotId;
    }

    public String getReserveDate() {
        return reserveDate;
    }

    public void setReserveDate(String reserveDate) {
        this.reserveDate = reserveDate;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public Integer getPeopleCount() {
        return peopleCount;
    }

    public void setPeopleCount(Integer peopleCount) {
        this.peopleCount = peopleCount;
    }
}
