package com.example.elderhealthexam.config;

import com.example.elderhealthexam.filter.JwtAuthenticationFilter;
import com.example.elderhealthexam.filter.RestAccessDeniedHandler;
import com.example.elderhealthexam.filter.RestAuthenticationEntryPoint;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * Spring Security 配置（Spring Security 6.x 新式 Lambda DSL）。
 *
 * <p>核心策略：完全无状态（STATELESS）+ JWT 过滤器 + 方法级权限注解。</p>
 *
 * <p>注意：{@code @EnableGlobalMethodSecurity} 在 Spring Security 6 中已移除，
 * 统一使用 {@link EnableMethodSecurity}。</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // 开启 @PreAuthorize / @PostAuthorize 等方法级注解
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final CorsConfigurationSource corsConfigurationSource;

    /** 无需认证即可访问的白名单路径 */
    private static final String[] WHITE_LIST = {
            // 认证相关
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/health",
            // 接口文档（Knife4j / Swagger / OpenAPI）
            "/doc.html",
            "/webjars/**",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/swagger-resources/**",
            // 静态资源与错误页
            "/favicon.ico",
            "/error",
            "/uploads/**",
            "/actuator/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 前后端分离 + JWT，无需 CSRF 防护；同时启用 CORS
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))

                // 不创建也不使用 HttpSession
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 关闭默认表单登录与 HTTP Basic
                .formLogin(formLogin -> formLogin.disable())
                .httpBasic(httpBasic -> httpBasic.disable())
                .logout(logout -> logout.disable())

                // 认证 / 授权失败时返回统一 JSON
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))

                // 接口访问规则（顺序敏感：具体路径在前）
                .authorizeHttpRequests(auth -> auth
                        // 异步请求（SseEmitter 完成时的 ASYNC 派发）与错误派发直接放行：
                        // 原始 REQUEST 已通过 JWT 与权限校验，ASYNC 派发只是同一请求的完成阶段，
                        // 若不放开会被再次鉴权并以 AccessDenied 中断，导致 SSE 连接异常/前端一直等待。
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        // 预检请求直接放行
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // 白名单
                        .requestMatchers(WHITE_LIST).permitAll()
                        // 示例：仅医护人员可访问的接口
                        .requestMatchers("/api/doctor/**").hasAnyRole("DOCTOR", "SYS_ADMIN")
                        // 示例：仅管理员可访问的接口
                        .requestMatchers("/api/admin/**").hasAnyRole("COMMUNITY_ADMIN", "SYS_ADMIN")
                        // 其余全部需要登录
                        .anyRequest().authenticated())

                // 把 JWT 过滤器放在用户名密码过滤器之前
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * 密码编码器：BCrypt。
     * <p>库中存的是 BCrypt 密文，登录时用 {@code matches(明文, 密文)} 校验。</p>
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 覆盖 Spring Boot 默认的内存用户配置。
     *
     * <p>本项目的认证完全由 JWT 过滤器完成，不需要 Spring Security 的
     * {@code UserDetailsService}。若不提供该 Bean，Spring Boot 会自动装配一个
     * {@code InMemoryUserDetailsManager} 并在启动日志里打印随机生成的
     * 「Using generated security password」，造成误导。</p>
     *
     * <p>这里返回一个始终抛异常的实现：任何走到用户名密码认证的请求都会失败，
     * 从而保证认证入口只有 JWT 一条路径。</p>
     */
    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("本系统使用 JWT 认证，不支持用户名密码直接认证");
        };
    }
}
