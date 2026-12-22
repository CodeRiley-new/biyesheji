package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "用户查询参数")
public class UserQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "角色编码：ELDER/DOCTOR/COMMUNITY_ADMIN/SYS_ADMIN")
    private String role;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "所属社区 ID")
    private Long communityId;
}
