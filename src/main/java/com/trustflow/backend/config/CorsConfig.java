package com.trustflow.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                // 重点修改：添加 http://localhost:5173
                /*
                 * .allowedOrigins(
                 * "http://localhost:5173",
                 * "http://localhost:3000",
                 * "http://localhost:8080"
                 * )
                 */
                .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*", "https://metamask.github.io")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true) // 建议改为 true，方便以后扩展
                .maxAge(3600);
    }
}
