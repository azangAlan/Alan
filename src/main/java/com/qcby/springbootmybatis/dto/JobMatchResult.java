package com.qcby.springbootmybatis.dto;
//返回给前端的岗位结构（字段名照抄 Match.vue 的表格）

import lombok.Data;

@Data
public class JobMatchResult {
    private String title;
    private String company;
    private String salary;
    private String city;
    private String experience;
    private String education;
    private int matchRate;  //匹配度，0-100
    private String description;
    private String matchReason;
    private String website;  //公司官网地址（AI 生成，用于“投递简历”跳转）

}
