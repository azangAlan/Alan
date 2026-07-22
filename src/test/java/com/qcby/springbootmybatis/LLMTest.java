package com.qcby.springbootmybatis;

import com.qcby.springbootmybatis.service.Assistant;
import com.qcby.springbootmybatis.service.AssistantFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
public class LLMTest {

    @Autowired
    private AssistantFactory assistantFactory;

    @Test
    public void ChatMemory(){
        Assistant assistant = assistantFactory.getAssistant("null;"); // 默认模型

        String answer1 = assistant.chat("888","我是环环");
        System.out.println("第一轮回答: " + answer1);

        String answer2 = assistant.chat("888","我是谁,我刚刚说了什么？");
        System.out.println("第二轮回答: " + answer2);

        String answer3 = assistant.chat("999","我是谁？");
        System.out.println("第三轮回答: " + answer3);

    }
}
