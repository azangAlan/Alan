package com.qcby.springbootmybatis.dao;

import com.qcby.springbootmybatis.entity.User;

import java.util.List;

public interface UserDao {

    User findByUsername(String username);

    List<User> findAll();
    List<User> findUser(User user);
    int addUser(User user);
    int updateUser(User user);
    int deleteUser(Integer id);
}
