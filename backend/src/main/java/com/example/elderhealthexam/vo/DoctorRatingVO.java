package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 医护人员服务评分汇总。
 */
@Data
@Schema(description = "医护人员评分汇总")
public class DoctorRatingVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "医护人员姓名")
    private String doctorName;

    @Schema(description = "评价总数")
    private Long reviewCount;

    @Schema(description = "平均综合评分（保留 2 位小数）")
    private BigDecimal avgOverallScore;

    @Schema(description = "平均服务态度评分")
    private BigDecimal avgAttitudeScore;

    @Schema(description = "平均专业水平评分")
    private BigDecimal avgProfessionalScore;

    @Schema(description = "平均准时程度评分")
    private BigDecimal avgPunctualityScore;

    @Schema(description = "好评率（4 分及以上占比，百分比）")
    private BigDecimal goodRate;

    @Schema(description = "差评数（1-2 分）")
    private Long badCount;
}
