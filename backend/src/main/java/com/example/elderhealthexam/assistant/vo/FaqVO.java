package com.example.elderhealthexam.assistant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * FAQ 返回体（含当前模型索引状态）。
 */
@Data
@Schema(description = "FAQ 详情")
public class FaqVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;
    private String question;
    private String answer;
    private String category;
    private Integer enabled;
    /** 是否已按当前 embedding 模型建立向量索引 */
    private Boolean indexed;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
