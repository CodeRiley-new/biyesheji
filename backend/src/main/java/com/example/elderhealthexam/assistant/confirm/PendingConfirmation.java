package com.example.elderhealthexam.assistant.confirm;

import com.example.elderhealthexam.dto.AppointmentDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/**
 * 待确认动作（保存在 Redis 中，TTL 到期自动失效）。
 */
@Data
public class PendingConfirmation implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 确认令牌 ID */
    private String confirmationId;

    /** 发起确认的用户 ID */
    private Long userId;

    /** 所属会话 ID */
    private Long conversationId;

    /** 动作类型：CREATE_APPOINTMENT / CANCEL_APPOINTMENT / MODIFY_APPOINTMENT / DISPATCH_APPOINTMENT */
    private String action;

    /** 目标预约 ID（取消、修改、派单时使用） */
    private Long targetId;

    /** 创建 / 修改预约时使用的完整参数 */
    private AppointmentDTO dto;

    /** 其他执行参数，例如取消原因、派单医生 ID */
    private Map<String, Object> payload;

    /** 展示给用户核对的摘要 */
    private Map<String, Object> summary;

    /** 确认卡片标题 */
    private String title;

    /** 过期时间（yyyy-MM-dd HH:mm:ss） */
    private String expiresAt;
}
