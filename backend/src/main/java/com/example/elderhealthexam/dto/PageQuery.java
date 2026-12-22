package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 分页查询基类。
 * <p>所有列表查询 DTO 继承本类，统一分页参数与排序约定。</p>
 */
@Data
@Schema(description = "分页查询参数")
public class PageQuery implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 当前页码，从 1 开始 */
    @Min(value = 1, message = "页码不能小于 1")
    @Schema(description = "当前页码，从 1 开始", example = "1", defaultValue = "1")
    private Long current = 1L;

    /** 每页条数 */
    @Min(value = 1, message = "每页条数不能小于 1")
    @Max(value = 200, message = "每页条数不能超过 200")
    @Schema(description = "每页条数", example = "10", defaultValue = "10")
    private Long size = 10L;

    /** 关键字（模糊搜索，各模块自行决定匹配字段） */
    @Schema(description = "关键字模糊搜索")
    private String keyword;
}
