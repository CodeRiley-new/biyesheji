package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户新增 / 修改参数（系统管理员使用）。
 */
@Data
@Schema(description = "用户参数")
public class UserDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    @NotBlank(message = "用户名不能为空")
    @Size(min = 2, max = 32, message = "用户名长度需在 2-32 位之间")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
    @Schema(description = "登录用户名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String username;

    /**
     * 密码：新增时必填，修改时留空表示不修改。
     *
     * <p><b>注意：</b>这里不能用 {@code @Size(min = 6)}。{@code @Size} 对空字符串同样生效，
     * 会把「留空不改密码」误判为「长度不足 6 位」。因此改用正则，允许两种合法输入：</p>
     * <ul>
     *   <li>空串或纯空白 —— 表示不修改密码（Service 层用 hasText 判断后跳过）；</li>
     *   <li>6-64 位不含空白的字符 —— 作为新密码。</li>
     * </ul>
     * <p>是否必填由 Service 层按场景判断（新增用户时密码不能为空）。</p>
     */
    @Pattern(regexp = "^\\s*$|^\\S{6,64}$", message = "密码需为 6-64 位且不含空格（留空表示不修改）")
    @Schema(description = "密码（修改时留空表示不修改）")
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Size(max = 32, message = "真实姓名不能超过 32 位")
    @Schema(description = "真实姓名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String realName;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    @Schema(description = "手机号")
    private String phone;

    @NotBlank(message = "角色不能为空")
    @Schema(description = "角色编码", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"ELDER", "DOCTOR", "COMMUNITY_ADMIN", "SYS_ADMIN"})
    private String role;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @Min(value = 0, message = "状态取值 0 或 1")
    @Max(value = 1, message = "状态取值 0 或 1")
    @Schema(description = "状态：1-启用，0-禁用", example = "1")
    private Integer status;

    @Size(max = 255, message = "备注不能超过 255 位")
    @Schema(description = "备注")
    private String remark;
}
