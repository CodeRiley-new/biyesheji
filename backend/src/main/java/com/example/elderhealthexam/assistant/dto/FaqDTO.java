package com.example.elderhealthexam.assistant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * FAQ 新增 / 修改参数。
 */
@Data
@Schema(description = "FAQ 参数")
public class FaqDTO {

    @Schema(description = "问题")
    private String question;

    @Schema(description = "答案")
    private String answer;

    @Schema(description = "分类，默认通用")
    private String category;

    @Schema(description = "是否启用：1-启用，0-停用")
    private Integer enabled;
}
