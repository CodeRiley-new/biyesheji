package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 老人档案返回体。
 * <p>在实体基础上补充「计算字段」与关联信息，供前端直接展示。</p>
 */
@Data
@Schema(description = "老人档案详情")
public class ElderlyVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "关联的登录账号 ID")
    private Long userId;

    @Schema(description = "关联账号用户名")
    private String username;

    @Schema(description = "姓名")
    private String name;

    @Schema(description = "性别：1-男，2-女")
    private Integer gender;

    @Schema(description = "性别文本")
    private String genderLabel;

    @Schema(description = "出生日期")
    private LocalDate birthDate;

    @Schema(description = "年龄（由出生日期计算）")
    private Integer age;

    @Schema(description = "身份证号")
    private String idCard;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "家庭住址")
    private String address;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @Schema(description = "紧急联系人")
    private String emergencyContact;

    @Schema(description = "紧急联系人电话")
    private String emergencyPhone;

    @Schema(description = "既往病史")
    private String medicalHistory;

    @Schema(description = "过敏史")
    private String allergyHistory;

    @Schema(description = "行动能力：1-自理，2-半失能，3-失能")
    private Integer mobility;

    @Schema(description = "行动能力文本")
    private String mobilityLabel;

    @Schema(description = "累计预约次数")
    private Long appointmentCount;

    @Schema(description = "最近一次上门体检时间")
    private LocalDateTime lastAppointmentTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
