package com.qcby.agent.mapper;

import com.qcby.agent.entity.UserEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Insert("INSERT INTO sys_user (username, password, role, guest_session_id, created_at, updated_at) " +
            "VALUES (#{username}, #{password}, #{role}, #{guestSessionId}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertUser(UserEntity user);

    @Select("SELECT id, username, password, role, guest_session_id AS guestSessionId, " +
            "created_at AS createdAt, updated_at AS updatedAt FROM sys_user WHERE username = #{username}")
    UserEntity selectByUsername(String username);

    @Select("SELECT id, username, password, role, guest_session_id AS guestSessionId, " +
            "created_at AS createdAt, updated_at AS updatedAt FROM sys_user WHERE id = #{id}")
    UserEntity selectById(Integer id);

    @Delete("DELETE FROM sys_user WHERE id = #{id}")
    int deleteById(Integer id);
}
