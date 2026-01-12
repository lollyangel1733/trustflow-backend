package com.trustflow.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import jakarta.servlet.http.HttpServletResponse; // 注意导入 jakarta 包

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // 修改 SecurityConfig.java 中的 securityFilterChain 方法

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized");
                        }))
                .authorizeHttpRequests(auth -> auth
                        // 1. 允许 OPTIONS (CORS 预检)
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // 2. 允许 /error (防止报错后递归 403)
                        .requestMatchers("/error").permitAll()

                        // 3. 允许 Auth 接口 (登录/获取Nonce)
                        // 注意：如果你的 server.servlet.context-path=/api/v1，这里要写 /auth/** 还是全路径取决于 Spring 版本
                        // 建议写 AntPathRequestMatcher 或者直接放宽策略
                        .requestMatchers("/auth/**", "/api/v1/auth/**").permitAll()

                        // 4. 【核心修改】全部放行！
                        // 把原来的 .anyRequest().authenticated() 改成 permitAll()
                        // 这样请求才能穿过 Spring Security，到达你的 Controller
                        .anyRequest().permitAll());

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(Arrays.asList(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "https://metamask.github.io"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
