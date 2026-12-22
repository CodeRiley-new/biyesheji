package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 预约单创建 / 修改参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "预约单参数")
public class AppointmentDTO extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    /** 老人 ID：管理员代约时必须指定；老人/家属不填则自动使用自己名下的档案 */
    @Schema(description = "老人 ID（管理员代约时必填；老人/家属不填则自动取本人档案）")
    private Long elderlyId;

    @NotNull(message = "体检套餐不能为空")
    @Schema(description = "体检套餐 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long packageId;

    @NotNull(message = "上门体检时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Schema(description = "上门体检时间", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2025-06-01 09:00:00")
    private java.time.LocalDateTime appointmentTime;

    @NotBlank(message = "上门地址不能为空")
    @Size(max = 255, message = "地址不能超过 255 位")
    @Schema(description = "上门地址", requiredMode = Schema.RequiredMode.REQUIRED)
    private String address;

    @NotBlank(message = "联系人不能为空")
    @Size(max = 32, message = "联系人不能超过 32 位")
    @Schema(description = "联系人姓名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String contactName;

    @NotBlank(message = "联系电话不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "联系电话格式不正确")
    @Schema(description = "联系人电话", requiredMode = Schema.RequiredMode.REQUIRED)
    private String contactPhone;

    @Size(max = 500, message = "备注不能超过 500 位")
    @Schema(description = "用户备注")
    private String remark;
}
