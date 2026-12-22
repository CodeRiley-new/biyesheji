package com.example.elderhealthexam.assistant.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.example.elderhealthexam.entity.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * AI 助手 FAQ 知识库表 ai_faq。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("ai_faq")
@Schema(description = "AI 助手 FAQ")
public class AiFaq extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @Schema(description = "问题")
    private String question;

    @Schema(description = "答案")
    private String answer;

    @Schema(description = "分类")
    private String category;

    @Schema(description = "是否启用：1-启用，0-停用")
    private Integer enabled;
}
