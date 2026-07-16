package com.qcby.springbootmybatis.dto;


import lombok.Data;

@Data
public class OptimizeRequest {
    private String content;
    private String type;
    //overall / language / structure / keywords

}
