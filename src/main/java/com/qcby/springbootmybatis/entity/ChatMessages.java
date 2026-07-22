package com.qcby.springbootmybatis.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "chat_messages")

public class ChatMessages {

    @Id
    private ObjectId id;// _id字段,唯一标识
    private String memoryId; // 聊天记录ID（复合键：userId_conversationId，支持多用户多会话）
    private String content;  //存储当前聊天记录列表的json字符串
}
