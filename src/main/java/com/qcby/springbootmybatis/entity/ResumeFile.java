package com.qcby.springbootmybatis.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 简历导出的图片 / PPT 文件，存到 MongoDB（集合 resume_file）。
 * 用 base64 字符串直接存进文档，小文件足够；大文件生产环境建议用 GridFS。
 */
@Data
@Document(collection = "resume_file")
public class ResumeFile {
    @Id
    private String id;
    private Integer resumeId;   // 关联的简历 id（MySQL resume 表）
    private Integer userId;     // 所属用户
    private String fileType;    // "image" 或 "ppt"
    private String fileName;    // 文件名，如 张三_简历.png
    private String data;        // 文件内容的 base64 编码（不含 data: 前缀）
    private String createdAt;   // 生成时间
}
