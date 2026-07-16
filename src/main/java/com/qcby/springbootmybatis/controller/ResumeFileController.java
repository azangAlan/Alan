package com.qcby.springbootmybatis.controller;

import com.qcby.springbootmybatis.common.Result;
import com.qcby.springbootmybatis.entity.ResumeFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.bind.annotation.*;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 简历图片 / PPT 文件接口（存 / 取都在 MongoDB）。
 * 前端把生成的文件转成 base64 传过来，后端原样存进 resume_file 集合；
 * 查看时再按 resumeId + fileType 取回 base64 交还给前端渲染 / 下载。
 */
@RestController
@RequestMapping("/resume/file")
@CrossOrigin
public class ResumeFileController {

    @Autowired
    private MongoTemplate mongoTemplate;

    // 保存（同一简历的同一类型文件覆盖更新）
    @PostMapping("/save")
    public Result save(@RequestBody ResumeFile file) {
        file.setCreatedAt(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        Criteria criteria = Criteria.where("resumeId").is(file.getResumeId())
                .and("fileType").is(file.getFileType());
        Query query = new Query(criteria);
        ResumeFile existing = mongoTemplate.findOne(query, ResumeFile.class);
        if (existing == null) {
            mongoTemplate.save(file);
        } else {
            Update update = new Update();
            update.set("data", file.getData());
            update.set("fileName", file.getFileName());
            update.set("userId", file.getUserId());
            update.set("createdAt", file.getCreatedAt());
            mongoTemplate.updateFirst(query, update, ResumeFile.class);
        }
        return Result.success();
    }

    // 取回某个文件（data 为纯 base64，前端自行拼 data: 前缀或转 Blob）
    @GetMapping("/get")
    public Result get(Integer resumeId, String fileType) {
        Criteria criteria = Criteria.where("resumeId").is(resumeId).and("fileType").is(fileType);
        ResumeFile file = mongoTemplate.findOne(new Query(criteria), ResumeFile.class);
        if (file == null) return Result.error("文件不存在");
        Map<String, Object> map = new HashMap<>();
        map.put("fileName", file.getFileName());
        map.put("fileType", file.getFileType());
        map.put("data", file.getData());
        return Result.success(map);
    }

    // 列出某简历已生成的文件类型（用于“查看”时判断有哪些可看）
    @GetMapping("/list")
    public Result list(Integer resumeId) {
        Criteria criteria = Criteria.where("resumeId").is(resumeId);
        Query query = new Query(criteria);
        query.fields().include("fileType").include("fileName");
        List<ResumeFile> files = mongoTemplate.find(query, ResumeFile.class);
        return Result.success(files);
    }
}
