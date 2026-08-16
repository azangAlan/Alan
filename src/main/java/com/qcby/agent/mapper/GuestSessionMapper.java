package com.qcby.agent.mapper;

import com.qcby.agent.entity.GuestSession;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

@Mapper
public interface GuestSessionMapper {

    @Insert("INSERT INTO guest_session (id, created_at, expires_at, user_id, last_ip) " +
            "VALUES (#{id}, #{createdAt}, #{expiresAt}, #{userId}, #{lastIp})")
    int insert(GuestSession guestSession);

    @Select("SELECT id, created_at AS createdAt, expires_at AS expiresAt, " +
            "user_id AS userId, last_ip AS lastIp FROM guest_session WHERE id = #{id}")
    GuestSession selectById(String id);

    @Delete("DELETE FROM guest_session WHERE id = #{id}")
    int deleteById(String id);

    @Delete("DELETE FROM guest_session WHERE expires_at < #{expiresBefore}")
    int deleteExpiredBefore(@Param("expiresBefore") LocalDateTime expiresBefore);
}
