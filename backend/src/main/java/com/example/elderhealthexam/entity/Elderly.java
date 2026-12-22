package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDate;

/**
 * 老人档案表 elderly。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("elderly")
@Schema(description = "老人档案")
public class Elderly extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 关联的登录账号 ID（sys_user.id），家属代预约时可为空 */
    @Schema(description = "关联的登录账号 ID")
    private Long userId;

    /** 姓名 */
    @Schema(description = "姓名", example = "张大爷")
    private String name;

    /** 性别：1-男，2-女 */
    @Schema(description = "性别：1-男，2-女", example = "1")
    private Integer gender;

    /** 出生日期 */
    @Schema(description = "出生日期")
    private LocalDate birthDate;

    /** 身份证号 */
    @Schema(description = "身份证号")
    private String idCard;

    /** 联系电话 */
    @Schema(description = "联系电话")
    private String phone;

    /** 家庭住址（上门体检地址） */
    @Schema(description = "家庭住址")
    private String address;

    /** 所属社区 ID */
    @Schema(description = "所属社区 ID")
    private Long communityId;

    /** 紧急联系人姓名 */
    @Schema(description = "紧急联系人姓名")
    private String emergencyContact;

    /** 紧急联系人电话 */
    @Schema(description = "紧急联系人电话")
    private String emergencyPhone;

    /** 既往病史 */
    @Schema(description = "既往病史")
    private String medicalHistory;

    /** 过敏史 */
    @Schema(description = "过敏史")
    private String allergyHistory;

    /** 行动能力：1-自理，2-半失能，3-失能 */
    @Schema(description = "行动能力：1-自理，2-半失能，3-失能", example = "1")
    private Integer mobility;
}
