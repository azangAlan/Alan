package com.qcby.agent.mapper;

import com.qcby.agent.entity.MemorySync;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface MemorySyncMapper {

    int insertRecord(@Param("userId") Integer userId,
                     @Param("sessionId") String sessionId,
                     @Param("conversationId") String conversationId,
                     @Param("memoryType") String memoryType,
                     @Param("createdAt") LocalDateTime createdAt);

    int deleteByUserAndConversation(@Param("userId") Integer userId,
                                    @Param("conversationId") String conversationId);

    int deleteByUserId(@Param("userId") Integer userId);
}
