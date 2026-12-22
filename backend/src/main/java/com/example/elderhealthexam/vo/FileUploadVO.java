package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 文件上传返回体。
 */
@Data
@AllArgsConstructor
@Schema(description = "文件上传结果")
public class FileUploadVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "原始文件名")
    private String originalName;

    @Schema(description = "保存后的相对路径，可直接作为 reportUrl 提交")
    private String url;

    @Schema(description = "文件大小（字节）")
    private Long size;

    @Schema(description = "Content-Type")
    private String contentType;
}
