package com.example.elderhealthexam.assistant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * FAQ 向量表 ai_faq_embedding。
 * <p>该表没有 deleted 字段，因此不继承 BaseEntity，避免 MyBatis-Plus 自动拼接 deleted 条件。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@TableName("ai_faq_embedding")
@Schema(description = "FAQ 向量")
public class AiFaqEmbedding implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @Schema(description = "FAQ ID")
    private Long faqId;

    @Schema(description = "分段序号")
    private Integer chunkNo;

    @Schema(description = "参与向量化的文本")
    private String chunkText;

    @Schema(description = "向量 JSON 浮点数组")
    private String embedding;

    @Schema(description = "向量模型名称")
    private String embeddingModel;

    @Schema(description = "向量维度")
    private Integer dimension;
}
