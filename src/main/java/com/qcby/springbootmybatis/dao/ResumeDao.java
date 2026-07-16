package com.qcby.springbootmybatis.dao;

import com.qcby.springbootmybatis.entity.Resume;

import java.util.List;

public interface ResumeDao {
    int addResume(Resume resume);
    int updateResume(Resume resume);
    int deleteResume(Integer userId);
    List<Resume> findByUserId(Integer userId);
    List<Resume> findAll();
}
