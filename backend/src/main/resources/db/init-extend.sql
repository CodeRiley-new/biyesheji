-- =============================================================================
--  老年社区上门体检预约管理系统 —— 扩展表结构（工作量扩充）
--
--  本脚本在 init.sql 的 6 张基础表之上新增 5 张表，合计 11 张表。
--  每张表都对应一个真实的业务闭环，而非凑数：
--
--    exam_item           体检项目字典：把体检项目从「一串字符串」拆成可维护的字典
--    exam_package_item   套餐-项目关联：真实多对多，一个套餐含多个项目、一个项目可属多个套餐
--    appointment_log     预约状态日志：每次状态变更留痕，可回溯完整流转轨迹（审计）
--    health_metric       健康指标跟踪：每次体检的血压/血糖等指标，支持多次趋势对比
--    service_review      服务评价：老人对医护人员的评分与评价，形成服务质量闭环
--
--  执行方式：随 init.sql 一起执行，或单独执行本文件。
-- =============================================================================

USE `elder_health_exam`;
SET NAMES utf8mb4;

-- =============================================================================
-- 7. exam_item 体检项目表
--    体检项目是「可复用的原子项」，由套餐通过 exam_package_item 组合引用。
-- =============================================================================
DROP TABLE IF EXISTS `exam_item`;
CREATE TABLE `exam_item`
(
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `item_code`       VARCHAR(32)  NOT NULL COMMENT '项目编码（唯一，如 BP、GLU）',
    `item_name`       VARCHAR(64)  NOT NULL COMMENT '项目名称',
    `item_category`   VARCHAR(32)  NOT NULL DEFAULT '基础检查' COMMENT '项目分类：基础检查/化验/影像/功能检查/中医体质',
    `unit`            VARCHAR(16)           DEFAULT NULL COMMENT '计量单位（如 mmHg、mmol/L）',
    `reference_range` VARCHAR(128)          DEFAULT NULL COMMENT '参考范围（如 90-139）',
    `description`     VARCHAR(500)          DEFAULT NULL COMMENT '项目说明',
    `price`           DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '单项价格（元）',
    `duration`        INT          NOT NULL DEFAULT 10 COMMENT '单项耗时（分钟）',
    `need_fasting`    TINYINT      NOT NULL DEFAULT 0 COMMENT '是否需空腹：1-是，0-否',
    `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `sort_order`      INT          NOT NULL DEFAULT 0 COMMENT '排序号（越小越靠前）',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_item_code` (`item_code`),
    KEY `idx_category` (`item_category`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='体检项目字典表';

-- =============================================================================
-- 8. exam_package_item 套餐-项目关联表（多对多中间表）
--    一条记录 = 某个套餐包含某个项目，可控制该项目在该套餐中的数量/必做与否。
-- =============================================================================
DROP TABLE IF EXISTS `exam_package_item`;
CREATE TABLE `exam_package_item`
(
    `id`         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `package_id` BIGINT   NOT NULL COMMENT '体检套餐 ID',
    `item_id`    BIGINT   NOT NULL COMMENT '体检项目 ID',
    `quantity`   INT      NOT NULL DEFAULT 1 COMMENT '该项目在套餐中的数量（如抽血次数）',
    `is_required` TINYINT NOT NULL DEFAULT 1 COMMENT '是否必做：1-必做，0-可选',
    `sort_order` INT      NOT NULL DEFAULT 0 COMMENT '套餐内展示顺序',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`    TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_package_item` (`package_id`, `item_id`, `deleted`),
    KEY `idx_package_id` (`package_id`),
    KEY `idx_item_id` (`item_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='套餐-项目关联表';

-- =============================================================================
-- 9. appointment_log 预约状态日志表
--    每次状态流转写一条，形成不可篡改的操作轨迹，便于审计与纠纷追溯。
-- =============================================================================
DROP TABLE IF EXISTS `appointment_log`;
CREATE TABLE `appointment_log`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_id` BIGINT       NOT NULL COMMENT '预约单 ID',
    `appointment_no` VARCHAR(32)           DEFAULT NULL COMMENT '预约单号（冗余，便于列表展示）',
    `from_status`    TINYINT      NOT NULL COMMENT '变更前状态',
    `to_status`      TINYINT      NOT NULL COMMENT '变更后状态',
    `action`         VARCHAR(32)  NOT NULL COMMENT '操作名称：提交/派单/接单/开始体检/提交报告/完成/取消',
    `operator_id`    BIGINT                DEFAULT NULL COMMENT '操作人 ID（sys_user.id）',
    `operator_name`  VARCHAR(32)           DEFAULT NULL COMMENT '操作人姓名（冗余）',
    `operator_role`  VARCHAR(32)           DEFAULT NULL COMMENT '操作人角色',
    `remark`         VARCHAR(500)          DEFAULT NULL COMMENT '备注（如取消原因、改派原医生）',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_appointment_id` (`appointment_id`),
    KEY `idx_operator_id` (`operator_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='预约状态日志表';

-- =============================================================================
-- 10. health_metric 健康指标跟踪表
--     一次体检会产生多条指标记录（血压、血糖、心率...），支持按时间查询趋势。
--     这是体检报告的结构化沉淀，相比报告里的文本字段更适合做趋势分析。
-- =============================================================================
DROP TABLE IF EXISTS `health_metric`;
CREATE TABLE `health_metric`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `elderly_id`     BIGINT       NOT NULL COMMENT '老人 ID',
    `appointment_id` BIGINT                DEFAULT NULL COMMENT '来源预约单 ID',
    `record_id`      BIGINT                DEFAULT NULL COMMENT '来源体检报告 ID',
    `metric_code`    VARCHAR(32)  NOT NULL COMMENT '指标编码：BP_HIGH/BP_LOW/HEART_RATE/BLOOD_SUGAR/BMI/WEIGHT/TEMPERATURE',
    `metric_name`    VARCHAR(32)  NOT NULL COMMENT '指标名称（冗余）',
    `metric_value`   DECIMAL(10, 2) NOT NULL COMMENT '指标值',
    `unit`           VARCHAR(16)           DEFAULT NULL COMMENT '单位',
    `normal_range`   VARCHAR(64)           DEFAULT NULL COMMENT '当次参考范围（冗余，便于历史回溯）',
    `abnormal_level` TINYINT      NOT NULL DEFAULT 0 COMMENT '异常等级：0-正常，1-偏高，2-偏高较多，3-偏低',
    `measured_at`    DATETIME     NOT NULL COMMENT '测量时间',
    `doctor_id`      BIGINT                DEFAULT NULL COMMENT '记录医生 ID',
    `remark`         VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_elderly_metric` (`elderly_id`, `metric_code`),
    KEY `idx_measured_at` (`measured_at`),
    KEY `idx_record_id` (`record_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='健康指标跟踪表';

-- =============================================================================
-- 11. service_review 服务评价表
--     老人/家属对已完成的上门体检服务打分，形成服务质量闭环，可统计医生好评率。
-- =============================================================================
DROP TABLE IF EXISTS `service_review`;
CREATE TABLE `service_review`
(
    `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_id`     BIGINT       NOT NULL COMMENT '关联预约单 ID（唯一：一单一评）',
    `appointment_no`     VARCHAR(32)           DEFAULT NULL COMMENT '预约单号（冗余）',
    `elderly_id`         BIGINT       NOT NULL COMMENT '老人 ID',
    `doctor_id`          BIGINT                DEFAULT NULL COMMENT '被评价的医护人员 ID',
    `reviewer_id`        BIGINT       NOT NULL COMMENT '评价人 ID',
    `reviewer_name`      VARCHAR(32)           DEFAULT NULL COMMENT '评价人姓名（冗余）',
    `overall_score`      TINYINT      NOT NULL COMMENT '综合评分 1-5',
    `attitude_score`     TINYINT               DEFAULT NULL COMMENT '服务态度评分 1-5',
    `professional_score` TINYINT               DEFAULT NULL COMMENT '专业水平评分 1-5',
    `punctuality_score`  TINYINT               DEFAULT NULL COMMENT '准时程度评分 1-5',
    `content`            VARCHAR(1000)         DEFAULT NULL COMMENT '评价内容',
    `is_anonymous`       TINYINT      NOT NULL DEFAULT 0 COMMENT '是否匿名：1-是，0-否',
    `reply_content`      VARCHAR(1000)         DEFAULT NULL COMMENT '管理员/医生回复',
    `reply_time`         DATETIME              DEFAULT NULL COMMENT '回复时间',
    `reply_by`           BIGINT                DEFAULT NULL COMMENT '回复人 ID',
    `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`            TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_appointment` (`appointment_id`, `deleted`),
    KEY `idx_doctor_id` (`doctor_id`),
    KEY `idx_elderly_id` (`elderly_id`),
    KEY `idx_overall_score` (`overall_score`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='服务评价表';
