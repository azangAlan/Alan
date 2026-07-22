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
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.List;


@RestController
@RequestMapping("/chat")
@CrossOrigin
public class AiController {
    @Autowired
    private AiBizService aiBizService;
    //接口1：聊天（按 userId + conversationId 隔离记忆）
    @PostMapping("/send")
    public Result chat(@RequestBody ChatRequest req){
        String reply= aiBizService.chat(req.getUserId(), req.getConversationId(), req.getMessage(), req.getModel());
        return Result.success(reply);
    }

    //接口4：删除指定会话（清掉后台 MongoDB 中的记忆数据）
    @PostMapping("/delete")
    public Result delete(@RequestBody ChatRequest req){
        aiBizService.deleteConversation(req.getUserId(), req.getConversationId());
        return Result.success();
    }
    //接口5：流式输出（SSE）
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseBodyEmitter streamChat(@RequestBody ChatRequest req) {
        System.out.println("[SSE-Backend] 收到流式请求: userId=" + req.getUserId() + " model=" + req.getModel());
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(120000L);
        aiBizService.streamChat(req.getUserId(), req.getConversationId(), req.getMessage(), req.getModel())
                .onPartialResponse(token -> {
                    try {
                        // SSE 协议格式：data: 内容\n\n
                        emitter.send("data: " + token + "\n\n");
                    } catch (IOException e) {
                        emitter.completeWithError(e);
                    }
                })
                .onCompleteResponse(response -> {
                    System.out.println("[SSE-Backend] 流式响应完成");
                    try {
                        emitter.send("data: [DONE]\n\n");
                    } catch (IOException ignored) {
                    }
                    emitter.complete();
                })
                .onError(e -> {
                    System.err.println("[SSE-Backend] 流式错误: " + e.getMessage());
                    emitter.completeWithError(e);
                })
                .start();
        return emitter;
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
