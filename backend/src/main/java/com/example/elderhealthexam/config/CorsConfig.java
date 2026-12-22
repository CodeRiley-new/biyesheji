package com.example.elderhealthexam.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * 跨域配置。
 *
 * <p>前后端分离部署时，前端（如 http://localhost:5173）访问后端需要跨域支持。
 * 这里以 {@link CorsConfigurationSource} Bean 的形式暴露，Spring Security 会直接复用它，
 * 避免「Security 层未放行预检请求导致 CORS 失效」的经典问题。</p>
 *
 * <p>生产环境请把 {@code allowedOriginPatterns} 收紧为真实域名。</p>
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        // 允许的前端来源（使用 Pattern 以便支持通配符与携带凭证）
        config.setAllowedOriginPatterns(List.of("*"));
        // 允许的请求方法
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS", "HEAD"));
        // 允许的请求头
        config.setAllowedHeaders(List.of("*"));
        // 允许前端读取的响应头（如下载文件时读取文件名）
        config.setExposedHeaders(List.of("Content-Disposition", "Authorization"));
        // 允许携带凭证（Cookie / Authorization）
        config.setAllowCredentials(true);
        // 预检请求缓存时间（秒），减少 OPTIONS 请求次数
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
