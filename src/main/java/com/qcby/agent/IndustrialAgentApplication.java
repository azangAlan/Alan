package com.qcby.agent;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@MapperScan("com.qcby.agent.mapper")
public class IndustrialAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(IndustrialAgentApplication.class, args);
    }
}
