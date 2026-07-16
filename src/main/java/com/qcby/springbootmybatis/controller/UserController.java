package com.qcby.springbootmybatis.controller;

import com.qcby.springbootmybatis.common.Result;
import com.qcby.springbootmybatis.dao.UserDao;
import com.qcby.springbootmybatis.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user")
@CrossOrigin
public class UserController {
    @Autowired
    private UserDao userDao;
    //  登录
    @PostMapping("/login")
    public Result login(@RequestBody User user) {
        User user1 = userDao.findByUsername(user.getUsername());
        if (user1 == null) {
            return Result.error("用户名不存在");
        }
        if (!user1.getPassword().equals(user.getPassword())) {
            return Result.error("密码错误");
        } else {
            user1.setPassword(null); // 返回前清空密码
            return Result.success(user1);
        }
    }

    //  注册
    @PostMapping("/register")
    public Result register(@RequestBody User user) {
        User user1 = userDao.findByUsername(user.getUsername());
        if (user1 != null) {
            return Result.error("用户名已存在");
        }
        int count = userDao.addUser(user);
        if (count > 0) {
            return Result.success();
        } else {
            return Result.error("注册失败");
        }
    }

    @RequestMapping("/getUser")
    public Result getUser() {
        List<User> users = userDao.findAll();
        return Result.success(users);
    }

    @RequestMapping("/findUser")
    public Result findUser(User user) {
        List<User> users = userDao.findUser(user);
        return Result.success(users);

    }

    @RequestMapping("/addUser")
    public Result addUser(User user){
        int count = userDao.addUser(user);
        if(count>0){
            return Result.success();
        }else{
            return Result.error("添加失败");
        }
    }

    @RequestMapping("/updateUser")
    public Result updateUser(User user) {
        int count = userDao.updateUser(user);
        if (count > 0) {
            return Result.success();
        } else {
            return Result.error("修改失败");
        }
    }

    @RequestMapping("/deleteUser")
    public Result deleteUser(Integer id){
            int count = userDao.deleteUser(id);
            if(count>0){
                return Result.success();
            } else {
                return Result.error("删除失败");
            }
    }
}
