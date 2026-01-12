package com.trustflow.backend.config;

import org.springframework.context.annotation.Configuration;
// 1. 补上这行关键的 import
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// 后端 WebConfig.java (放在 config 包下)
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 映射 http://localhost:8080/storage/** -> 本地项目根目录下的 storage 文件夹
        // 注意：file:storage/ 后面一定要带 "/"
        registry.addResourceHandler("/storage/**")
                .addResourceLocations("file:storage/");
    }
}