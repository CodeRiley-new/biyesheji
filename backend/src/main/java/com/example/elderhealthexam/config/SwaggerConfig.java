package com.example.elderhealthexam.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置（基于 springdoc-openapi3，UI 由 Knife4j 提供）。
 *
 * <ul>
 *   <li>Knife4j 文档地址：<a href="http://localhost:8080/doc.html">http://localhost:8080/doc.html</a></li>
 *   <li>Swagger UI 地址：<a href="http://localhost:8080/swagger-ui.html">http://localhost:8080/swagger-ui.html</a></li>
 *   <li>OpenAPI JSON：<a href="http://localhost:8080/v3/api-docs">http://localhost:8080/v3/api-docs</a></li>
 * </ul>
 */
@Configuration
public class SwaggerConfig {

    private static final String SECURITY_SCHEME_NAME = "Bearer";

    @Bean
    public OpenAPI elderHealthExamOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("老年社区上门体检预约管理系统 API")
                        .description("""
                                社区老年人上门体检预约服务接口文档。

                                **使用步骤**
                                1. 调用 `POST /api/auth/login` 获取 token（测试账号 admin / 123456）；
                                2. 点击右上角「Authorize」，填入返回的 token；
                                3. 之后即可调试需要登录的接口。

                                **角色说明**
                                | 角色编码 | 说明 |
                                | --- | --- |
                                | ELDER | 老人 / 家属 |
                                | DOCTOR | 医护人员 |
                                | COMMUNITY_ADMIN | 社区管理员 |
                                | SYS_ADMIN | 系统管理员 |
                                """)
                        .version("1.0.0")
                        .contact(new Contact().name("elder-health-exam").email("dev@example.com"))
                        .license(new License().name("Apache 2.0").url("https://www.apache.org/licenses/LICENSE-2.0")))
                // 声明全局的 Bearer Token 认证方式，配合 Authorize 按钮使用
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .in(SecurityScheme.In.HEADER)
                                .description("请输入登录接口返回的 token（不需要手动加 Bearer 前缀）")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
