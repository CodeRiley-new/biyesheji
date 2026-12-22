package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * 老人档案新增 / 修改参数。
 */
@Data
@Schema(description = "老人档案参数")
public class ElderlyDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 修改时必填；新增时忽略 */
    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    /** 关联的登录账号 ID（家属代建档案时可为空） */
    @Schema(description = "关联的登录账号 ID")
    private Long userId;

    @NotBlank(message = "老人姓名不能为空")
    @Size(max = 32, message = "姓名长度不能超过 32 位")
    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张大爷")
    private String name;

    @Min(value = 1, message = "性别取值只能是 1-男 或 2-女")
    @Max(value = 2, message = "性别取值只能是 1-男 或 2-女")
    @Schema(description = "性别：1-男，2-女", example = "1")
    private Integer gender;

    @Schema(description = "出生日期", example = "1948-05-12")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate birthDate;

    @Pattern(regexp = "^$|(^\\d{15}$)|(^\\d{17}([0-9]|X|x)$)", message = "身份证号格式不正确")
    @Schema(description = "身份证号")
    private String idCard;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    @Schema(description = "联系电话", example = "13800000004")
    private String phone;

    @Size(max = 255, message = "地址长度不能超过 255 位")
    @Schema(description = "家庭住址（上门体检地址）")
    private String address;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @Schema(description = "紧急联系人姓名")
    private String emergencyContact;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "紧急联系人手机号格式不正确")
    @Schema(description = "紧急联系人电话")
    private String emergencyPhone;

    @Size(max = 500, message = "既往病史长度不能超过 500 位")
    @Schema(description = "既往病史")
    private String medicalHistory;

    @Size(max = 500, message = "过敏史长度不能超过 500 位")
    @Schema(description = "过敏史")
    private String allergyHistory;

    @Min(value = 1, message = "行动能力取值 1-3")
    @Max(value = 3, message = "行动能力取值 1-3")
    @Schema(description = "行动能力：1-自理，2-半失能，3-失能", example = "1")
    private Integer mobility;
}
