package com.qcby.springbootmybatis.controller;

import com.qcby.springbootmybatis.common.Result;
import com.qcby.springbootmybatis.dao.ResumeDao;
import com.qcby.springbootmybatis.entity.Resume;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/resume")
@CrossOrigin
public class ResumeController {

    @Autowired
    private ResumeDao resumeDao;

    //新增用户简历
    @PostMapping("/add")
    public Result add(@RequestBody Resume resume){
        int count = resumeDao.addResume(resume);
        if(count>0){
            return Result.success();
        }
        else return Result.error("添加失败");
    }

    //修改简历
    @PostMapping("/update")
    public Result update(@RequestBody Resume resume){
        int count = resumeDao.updateResume(resume);
        if(count>0){
            return Result.success();
        }
        else return Result.error("修改失败");
    }

    //删除简历
    @PostMapping("/delete")
    public Result delete(Integer id) {
        int count = resumeDao.deleteResume(id);
        if (count > 0) {
            return Result.success();
        } else return Result.error("删除失败");
    }


    // 查询某个用户的所有简历
    @GetMapping("/listByUser")
    public Result listByUser(Integer userId){
        List<Resume> list =resumeDao.findByUserId(userId);
        return Result.success(list);
    }


    // 查询所有简历（管理用）
    @GetMapping("/list")
    public Result list() {
        List<Resume> list = resumeDao.findAll();
        return Result.success(list);
    }
}
