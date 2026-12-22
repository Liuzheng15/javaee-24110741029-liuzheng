package com.example.labreserve.vo;

/**
 * 下拉选项用的简单视图对象，避免把 Entity（含 password 等字段）直接丢给页面。
 */
public class OptionVO {

    private Long id;
    private String label;

    public OptionVO() {
    }

    public OptionVO(Long id, String label) {
        this.id = id;
        this.label = label;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}
