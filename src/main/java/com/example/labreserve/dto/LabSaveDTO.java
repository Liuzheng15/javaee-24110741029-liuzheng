package com.example.labreserve.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 实验室新增/编辑表单。
 */
public class LabSaveDTO {

    private Long id;

    @NotBlank(message = "请输入实验室名称")
    @Size(max = 64, message = "名称最长 64 个字符")
    private String name;

    @Size(max = 128, message = "位置最长 128 个字符")
    private String location;

    @NotNull(message = "请输入容量")
    @Min(value = 1, message = "容量至少为 1")
    @Max(value = 500, message = "容量不能超过 500")
    private Integer capacity;

    /** 负责教师，可不填 */
    private Long ownerId;

    /** 1 = 免审批 */
    private Integer autoApprove = 0;

    @Size(max = 255, message = "简介最长 255 个字符")
    private String description;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public Integer getAutoApprove() {
        return autoApprove;
    }

    public void setAutoApprove(Integer autoApprove) {
        this.autoApprove = autoApprove;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
