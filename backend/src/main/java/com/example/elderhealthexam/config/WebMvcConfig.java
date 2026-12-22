package com.example.elderhealthexam.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 静态资源配置：把上传目录映射为 {@code /uploads/**} 可访问的资源。
 *
 * <p>生产环境建议改为由 Nginx 直接托管文件，或接入对象存储（OSS/MinIO）。</p>
 */
@Slf4j
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Paths.get(uploadDir).toAbsolutePath().normalize();
        String location = dir.toUri().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
        log.info("上传文件目录映射: /uploads/** -> {}", location);
    }
}
