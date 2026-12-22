package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 注册请求参数（框架示例，业务逻辑待完善）。
 */
@Data
@Schema(description = "注册请求参数")
public class RegisterDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "用户名不能为空")
    @Schema(description = "用户名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String username;

    @NotBlank(message = "密码不能为空")
    @Schema(description = "密码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Schema(description = "真实姓名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String realName;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "角色编码", example = "ELDER",
            allowableValues = {"ELDER", "DOCTOR", "COMMUNITY_ADMIN", "SYS_ADMIN"})
    private String role;
}
