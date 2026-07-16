package com.qcby.springbootmybatis.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qcby.springbootmybatis.dao.ResumeDao;
import com.qcby.springbootmybatis.dto.JobMatchResult;
import com.qcby.springbootmybatis.entity.Resume;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service   //用Spring管理它，Controller能注入
public class AiBizService {

    @Autowired
    private Assistant assistant;
    @Autowired
    private ResumeDao resumeDao;

    private final ObjectMapper objectMapper = new ObjectMapper();

    //方法1，聊天
    public String chat(Integer userId, String message) {
        int memoryId = (userId==null) ? 0:userId;
        return assistant.chat(memoryId, message);//直接转发，记忆由 MongoDB 管
    }

    //方法2：简历优化
    public String optimizeResume(String content,String type) {

        String prompt = "你是一位专业的简历优化顾问。\n优化方向：" + type + "\n请优化以下简历内容：\n" + content;
        return assistant.chatNoMemory(prompt);  //无记忆对话
    }

    //方法3：岗位匹配
    public List<JobMatchResult> matchJob(String keyword, String salary, String city, Integer userId){
        String resumeText=buildResumeText(userId);

        String prompt = "你是专业的招聘顾问。请根据以下条件推荐合适的岗位。\n" +
                resumeText+"\n\n"+
                "严格要求：只返回一个 JSON 数组，不要任何解释文字，不要使用 markdown 代码块。\n" +
                "每个元素必须包含字段：title(职位名称), company(公司), salary(薪资如15k-25k), " +
                "city(城市), experience(经验要求), education(学历要求), " +
                "matchRate(匹配度，0-100的整数), description(职位描述), matchReason(匹配原因), " +
                "website(该公司官网地址，必须是完整 http(s) 链接，如 https://www.example.com)。\n" +
                "请至少返回 5 个岗位。\n" +
                "关键词：" + keyword + "\n" +
                "期望薪资：" + salary + "\n" +
                "期望城市：" + city;
        String raw =assistant.chatNoMemory(prompt);
        return praseJobs(raw);

    }

    private String buildResumeText(Integer userId) {
        if (userId == null) return "（未提供用户信息，无法获取简历）";
        List<Resume> resumes = resumeDao.findByUserId(userId);
        if (resumes == null || resumes.isEmpty()) return "（该用户暂未填写简历）";
        Resume r = resumes.get(0);
        return "姓名：" + r.getName() +
                "，学历：" + r.getEducation() + "，毕业院校：" + r.getSchool() +
                "\n技能：" + r.getSkill() +
                "\n工作经历：" + r.getWorkExperience() +
                "\n项目经历：" + r.getProjectExperience();
    }

    // 把 AI 返回的字符串解析成岗位列表（兼容 ```json 包裹 / 前后废话）
    private List<JobMatchResult> praseJobs(String raw) {
        if (raw==null||raw.isBlank()){
            return new ArrayList<>();
        }
        String json=raw.trim();

        //1.去掉  ```json...'''包裹
        if (json.startsWith("```")) {
            int firstBracket = json.indexOf('[');
            int lastBracket = json.lastIndexOf(']');
            if (firstBracket != -1 && lastBracket != -1 && lastBracket > firstBracket) {
                json = json.substring(firstBracket, lastBracket + 1);
            }
        }
        // 2. 兜底：截取最外层 [ ... ]
        int start = json.indexOf('[');
        int end = json.lastIndexOf(']');
        if (start != -1 && end != -1 && end > start) {
            json = json.substring(start, end + 1);
        }

        try {
            return objectMapper.readValue(json, new TypeReference<List<JobMatchResult>>() {});
        } catch (JsonMappingException e) {
            e.printStackTrace();
            return new ArrayList<>();
        } catch (Exception e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }






        }