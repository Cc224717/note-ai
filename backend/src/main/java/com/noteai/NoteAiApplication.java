package com.noteai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.noteai.mapper")
public class NoteAiApplication {
    public static void main(String[] args) {
        SpringApplication.run(NoteAiApplication.class, args);
    }
}
