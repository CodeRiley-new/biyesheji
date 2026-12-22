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
 * AI 会话表 ai_conversation。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("ai_conversation")
@Schema(description = "AI 助手会话")
public class AiConversation extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 所属用户 ID */
    @Schema(description = "所属用户 ID")
    private Long userId;

    /** 会话标题（取第一条用户消息前 30 字） */
    @Schema(description = "会话标题")
    private String title;

    /** 会话摘要 */
    @Schema(description = "会话摘要")
    private String summary;
}
