package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 实体公共字段基类。
 * <p>包含主键、创建/更新时间（自动填充）与逻辑删除标记。</p>
 *
 * <p><b>注意：</b>本类不要标注 {@code @Accessors(chain = true)}。
 * 子实体各自标注了该注解，但 Lombok 为基类字段生成的 setter 不会返回子类型，
 * 形如 {@code new Appointment().setId(1L).setStatus(0)} 的链式调用会编译失败。
 * 因此涉及基类字段（id / createTime / updateTime / deleted）的赋值请拆成独立语句，
 * 例如：{@code Appointment a = new Appointment(); a.setId(1L); a.setStatus(0);}</p>
 */
@Data
public class BaseEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "主键 ID")
    private Long id;

    /** 创建时间：插入时自动填充 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /** 更新时间：插入与更新时自动填充 */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    /** 逻辑删除标记：0-未删除，1-已删除 */
    @TableLogic
    @TableField(value = "deleted")
    @Schema(description = "逻辑删除标记：0-正常，1-已删除", example = "0")
    private Integer deleted;
}
