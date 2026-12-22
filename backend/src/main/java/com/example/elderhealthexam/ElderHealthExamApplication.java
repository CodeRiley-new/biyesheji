package com.example.elderhealthexam;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * 老年社区上门体检预约管理系统 —— 启动类。
 *
 * @author example
 */
@SpringBootApplication
@EnableTransactionManagement
@MapperScan({"com.example.elderhealthexam.mapper", "com.example.elderhealthexam.assistant.mapper"})
public class ElderHealthExamApplication {

    public static void main(String[] args) {
        SpringApplication.run(ElderHealthExamApplication.class, args);
        System.out.println("""

                ============================================================
                  老年社区上门体检预约管理系统 后端启动成功
                  Knife4j 文档: http://localhost:8080/doc.html
                  Swagger  文档: http://localhost:8080/swagger-ui.html
                  健康检查:     http://localhost:8080/api/auth/health
                ============================================================
                """);
    }
}
