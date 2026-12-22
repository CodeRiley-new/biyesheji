package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 系统用户表 sys_user。
 * <p>涵盖四类角色：老人/家属、医护人员、社区管理员、系统管理员。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
@Schema(description = "系统用户")
public class SysUser extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 登录用户名 */
    @Schema(description = "登录用户名", example = "admin")
    private String username;

    /** 密码（BCrypt 加密存储） */
    @Schema(description = "密码（BCrypt 密文，响应中不会返回）")
    private String password;

    /** 真实姓名 */
    @Schema(description = "真实姓名", example = "系统管理员")
    private String realName;

    /** 手机号 */
    @Schema(description = "手机号", example = "13800000000")
    private String phone;

    /** 角色编码：ELDER-老人/家属，DOCTOR-医护人员，COMMUNITY_ADMIN-社区管理员，SYS_ADMIN-系统管理员 */
    @Schema(description = "角色编码", example = "SYS_ADMIN",
            allowableValues = {"ELDER", "DOCTOR", "COMMUNITY_ADMIN", "SYS_ADMIN"})
    private String role;

    /** 所属社区 ID */
    @Schema(description = "所属社区 ID")
    private Long communityId;

    /** 头像地址 */
    @Schema(description = "头像地址")
    private String avatar;

    /** 状态：1-启用，0-禁用 */
    @Schema(description = "状态：1-启用，0-禁用", example = "1")
    private Integer status;

    /** 备注 */
    @Schema(description = "备注")
    private String remark;
}
