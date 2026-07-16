package com.qcby.springbootmybatis.controller;
//把 Service 暴露成网址

import com.qcby.springbootmybatis.common.Result;
import com.qcby.springbootmybatis.dto.ChatRequest;

import com.qcby.springbootmybatis.dto.JobMatchResult;
import com.qcby.springbootmybatis.dto.MatchRequset;
import com.qcby.springbootmybatis.dto.OptimizeRequest;
import com.qcby.springbootmybatis.service.AiBizService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/chat")
@CrossOrigin
public class AiController {
    @Autowired
    private AiBizService aiBizService;
    //接口1：聊天
    @PostMapping("/send")
    public Result chat(@RequestBody ChatRequest req){
        String reply= aiBizService.chat(req.getUserId(), req.getMessage());
        return Result.success(reply);
    }

    //接口2：简历优化
    @PostMapping("/optimizeresume")
    public Result optimize(@RequestBody OptimizeRequest req){
        String result=aiBizService.optimizeResume(req.getContent(),req.getType());
        return Result.success(result);

    }

    //接口3：岗位匹配
    @PostMapping("/matchjob")
    public Result matchJob(@RequestBody MatchRequset req){
        List<JobMatchResult> jobs=aiBizService.matchJob(req.getKeyword(),req.getSalary(),req.getCity(),req.getUserId());
        return Result.success(jobs);
    }


}
