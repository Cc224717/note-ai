package com.noteai.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI noteAiOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("NoteAI API")
                        .description("智能知识笔记系统接口文档（Springdoc / Swagger）")
                        .version("1.0.0"));
    }
}
