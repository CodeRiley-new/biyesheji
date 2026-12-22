-- =============================================================================
--  老年社区上门体检预约管理系统 —— AI 预约助手相关表
--
--  说明：
--    * 本脚本独立于 init.sql / init-extend.sql，仅新增 3 张 AI 审计表；
--    * 全部使用 CREATE TABLE IF NOT EXISTS，不会 DROP / TRUNCATE 任何已有表；
--    * 字段命名与现有表保持一致：create_time / update_time / deleted。
--
--  执行方式：
--    mysql -uroot -p < backend/src/main/resources/db/ai-assistant.sql
-- =============================================================================

USE `elder_health_exam`;
SET NAMES utf8mb4;

-- =============================================================================
-- 1. ai_conversation AI 会话表
-- =============================================================================
CREATE TABLE IF NOT EXISTS `ai_conversation`
(
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `user_id`     BIGINT      NOT NULL COMMENT '所属用户 ID（sys_user.id）',
    `title`       VARCHAR(100)         DEFAULT NULL COMMENT '会话标题（取第一条用户消息前 30 字）',
    `summary`     VARCHAR(500)         DEFAULT NULL COMMENT '会话摘要',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_update_time` (`update_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 助手会话表';

-- =============================================================================
-- 2. ai_message AI 会话消息表
--    role 支持 system / user / assistant / tool
--    assistant 消息的 tool_calls 以模型返回的 JSON 原样保存
--    tool 消息通过 tool_call_id 关联对应的 assistant tool_calls
-- =============================================================================
CREATE TABLE IF NOT EXISTS `ai_message`
(
    `id`              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `conversation_id` BIGINT      NOT NULL COMMENT '会话 ID',
    `role`            VARCHAR(16) NOT NULL COMMENT '角色：system/user/assistant/tool',
    `content`         TEXT                 DEFAULT NULL COMMENT '消息文本',
    `tool_calls`      TEXT                 DEFAULT NULL COMMENT 'assistant 消息的 tool_calls JSON',
    `tool_call_id`    VARCHAR(64)          DEFAULT NULL COMMENT 'tool 消息关联的 tool_call id',
    `name`            VARCHAR(64)          DEFAULT NULL COMMENT '工具名称（tool 消息）',
    `create_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_id` (`conversation_id`),
    KEY `idx_conversation_role` (`conversation_id`, `role`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 助手会话消息表';

-- =============================================================================
-- 3. ai_tool_call AI 工具调用审计表
--    每次工具执行写一条，参数与结果脱敏后截断保存
-- =============================================================================
CREATE TABLE IF NOT EXISTS `ai_tool_call`
(
    `id`              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `conversation_id` BIGINT      NOT NULL COMMENT '会话 ID',
    `trace_id`        VARCHAR(64)          DEFAULT NULL COMMENT '链路追踪 ID',
    `tool_name`       VARCHAR(64) NOT NULL COMMENT '工具名称',
    `arguments`       TEXT                 DEFAULT NULL COMMENT '参数摘要（脱敏、截断）',
    `result_summary`  TEXT                 DEFAULT NULL COMMENT '结果摘要（截断）',
    `success`         TINYINT     NOT NULL DEFAULT 0 COMMENT '是否成功：1-成功，0-失败',
    `latency_ms`      BIGINT               DEFAULT 0 COMMENT '执行耗时（毫秒）',
    `create_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_id` (`conversation_id`),
    KEY `idx_trace_id` (`trace_id`),
    KEY `idx_tool_name` (`tool_name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 助手工具调用审计表';
