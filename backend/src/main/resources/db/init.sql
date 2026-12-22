-- =============================================================================
--  老年社区上门体检预约管理系统 —— 数据库初始化脚本
--  数据库：MySQL 8.0（兼容 5.7）
--  字符集：utf8mb4 / utf8mb4_general_ci
--
--  执行方式：
--    mysql -uroot -p < init.sql
--  或在 Navicat / DataGrip 中直接打开本文件并执行。
--
--  说明：所有表均带 create_time / update_time / deleted（逻辑删除）三个公共字段，
--       与后端 BaseEntity 一一对应。deleted：0-正常，1-已删除。
-- =============================================================================

CREATE DATABASE IF NOT EXISTS `elder_health_exam`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;

USE `elder_health_exam`;

-- 为避免外键约束导致的建表顺序问题，先关闭外键检查
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- =============================================================================
-- 1. sys_user 系统用户表
--    角色：ELDER-老人/家属，DOCTOR-医护人员，COMMUNITY_ADMIN-社区管理员，SYS_ADMIN-系统管理员
-- =============================================================================
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `username`     VARCHAR(32)  NOT NULL COMMENT '登录用户名',
    `password`     VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 密文）',
    `real_name`    VARCHAR(32)           DEFAULT NULL COMMENT '真实姓名',
    `phone`        VARCHAR(20)           DEFAULT NULL COMMENT '手机号',
    `role`         VARCHAR(32)  NOT NULL DEFAULT 'ELDER' COMMENT '角色编码：ELDER/DOCTOR/COMMUNITY_ADMIN/SYS_ADMIN',
    `community_id` BIGINT                DEFAULT NULL COMMENT '所属社区 ID',
    `avatar`       VARCHAR(255)          DEFAULT NULL COMMENT '头像地址',
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `remark`       VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_role` (`role`),
    KEY `idx_phone` (`phone`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

-- =============================================================================
-- 2. elderly 老人档案表
-- =============================================================================
DROP TABLE IF EXISTS `elderly`;
CREATE TABLE `elderly`
(
    `id`                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `user_id`           BIGINT               DEFAULT NULL COMMENT '关联登录账号 ID（家属代预约时可为空）',
    `name`              VARCHAR(32) NOT NULL COMMENT '姓名',
    `gender`            TINYINT              DEFAULT 1 COMMENT '性别：1-男，2-女',
    `birth_date`        DATE                 DEFAULT NULL COMMENT '出生日期',
    `id_card`           VARCHAR(20)          DEFAULT NULL COMMENT '身份证号',
    `phone`             VARCHAR(20)          DEFAULT NULL COMMENT '联系电话',
    `address`           VARCHAR(255)         DEFAULT NULL COMMENT '家庭住址（上门体检地址）',
    `community_id`      BIGINT               DEFAULT NULL COMMENT '所属社区 ID',
    `emergency_contact` VARCHAR(32)          DEFAULT NULL COMMENT '紧急联系人姓名',
    `emergency_phone`   VARCHAR(20)          DEFAULT NULL COMMENT '紧急联系人电话',
    `medical_history`   VARCHAR(500)         DEFAULT NULL COMMENT '既往病史',
    `allergy_history`   VARCHAR(500)         DEFAULT NULL COMMENT '过敏史',
    `mobility`          TINYINT              DEFAULT 1 COMMENT '行动能力：1-自理，2-半失能，3-失能',
    `create_time`       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`           TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_name` (`name`),
    KEY `idx_community_id` (`community_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='老人档案表';

-- =============================================================================
-- 3. exam_package 体检套餐表
-- =============================================================================
DROP TABLE IF EXISTS `exam_package`;
CREATE TABLE `exam_package`
(
    `id`           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `package_name` VARCHAR(64)    NOT NULL COMMENT '套餐名称',
    `package_code` VARCHAR(32)             DEFAULT NULL COMMENT '套餐编码',
    `description`  VARCHAR(500)            DEFAULT NULL COMMENT '套餐说明',
    `items`        VARCHAR(1000)           DEFAULT NULL COMMENT '包含的体检项目',
    `price`        DECIMAL(10, 2)          DEFAULT 0.00 COMMENT '价格（元）',
    `duration`     INT                     DEFAULT 60 COMMENT '预计耗时（分钟）',
    `target_crowd` VARCHAR(255)            DEFAULT NULL COMMENT '适用人群说明',
    `status`       TINYINT        NOT NULL DEFAULT 1 COMMENT '是否启用：1-启用，0-停用',
    `create_time`  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_package_code` (`package_code`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='体检套餐表';

-- =============================================================================
-- 4. appointment 预约单表（核心业务表）
--    状态：0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消
-- =============================================================================
DROP TABLE IF EXISTS `appointment`;
CREATE TABLE `appointment`
(
    `id`               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_no`   VARCHAR(32) NOT NULL COMMENT '预约单号',
    `elderly_id`       BIGINT      NOT NULL COMMENT '老人 ID',
    `family_id`        BIGINT               DEFAULT NULL COMMENT '下单人 ID（老人本人或家属）',
    `package_id`       BIGINT               DEFAULT NULL COMMENT '体检套餐 ID',
    `doctor_id`        BIGINT               DEFAULT NULL COMMENT '派单的医护人员 ID',
    `appointment_time` DATETIME             DEFAULT NULL COMMENT '上门体检时间',
    `address`          VARCHAR(255)         DEFAULT NULL COMMENT '上门地址',
    `contact_name`     VARCHAR(32)          DEFAULT NULL COMMENT '联系人姓名',
    `contact_phone`    VARCHAR(20)          DEFAULT NULL COMMENT '联系人电话',
    `status`           TINYINT     NOT NULL DEFAULT 0 COMMENT '状态：0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消',
    `remark`           VARCHAR(500)         DEFAULT NULL COMMENT '用户备注',
    `cancel_reason`    VARCHAR(255)         DEFAULT NULL COMMENT '取消原因',
    `dispatch_time`    DATETIME             DEFAULT NULL COMMENT '派单时间',
    `finish_time`      DATETIME             DEFAULT NULL COMMENT '完成时间',
    `create_time`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_appointment_no` (`appointment_no`),
    KEY `idx_elderly_id` (`elderly_id`),
    KEY `idx_doctor_id` (`doctor_id`),
    KEY `idx_status` (`status`),
    KEY `idx_appointment_time` (`appointment_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='体检预约单表';

-- =============================================================================
-- 5. health_record 体检报告表
-- =============================================================================
DROP TABLE IF EXISTS `health_record`;
CREATE TABLE `health_record`
(
    `id`                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_id`      BIGINT        NOT NULL COMMENT '关联预约单 ID',
    `elderly_id`          BIGINT        NOT NULL COMMENT '老人 ID',
    `doctor_id`           BIGINT                 DEFAULT NULL COMMENT '出具体检报告的医护人员 ID',
    `report_no`           VARCHAR(32)            DEFAULT NULL COMMENT '报告编号',
    `height`              DECIMAL(5, 2)          DEFAULT NULL COMMENT '身高（cm）',
    `weight`              DECIMAL(5, 2)          DEFAULT NULL COMMENT '体重（kg）',
    `bmi`                 DECIMAL(5, 2)          DEFAULT NULL COMMENT '体重指数 BMI',
    `blood_pressure_high` INT                    DEFAULT NULL COMMENT '收缩压（mmHg）',
    `blood_pressure_low`  INT                    DEFAULT NULL COMMENT '舒张压（mmHg）',
    `heart_rate`          INT                    DEFAULT NULL COMMENT '心率（次/分）',
    `blood_sugar`         DECIMAL(5, 2)          DEFAULT NULL COMMENT '血糖（mmol/L）',
    `temperature`         DECIMAL(4, 2)          DEFAULT NULL COMMENT '体温（℃）',
    `conclusion`          VARCHAR(1000)          DEFAULT NULL COMMENT '体检结论 / 总体评估',
    `suggestion`          VARCHAR(1000)          DEFAULT NULL COMMENT '健康指导建议',
    `abnormal_items`      VARCHAR(500)           DEFAULT NULL COMMENT '异常项提示',
    `report_url`          VARCHAR(255)           DEFAULT NULL COMMENT '报告附件地址（PDF/图片）',
    `report_time`         DATETIME               DEFAULT NULL COMMENT '报告出具时间',
    `create_time`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`             TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_report_no` (`report_no`),
    KEY `idx_appointment_id` (`appointment_id`),
    KEY `idx_elderly_id` (`elderly_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='体检报告表';

-- =============================================================================
-- 6. doctor_schedule 医护人员排班表
-- =============================================================================
DROP TABLE IF EXISTS `doctor_schedule`;
CREATE TABLE `doctor_schedule`
(
    `id`                BIGINT  NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `doctor_id`         BIGINT  NOT NULL COMMENT '医护人员 ID',
    `community_id`      BIGINT           DEFAULT NULL COMMENT '所属社区 ID',
    `schedule_date`     DATE    NOT NULL COMMENT '排班日期',
    `start_time`        TIME             DEFAULT NULL COMMENT '班次开始时间',
    `end_time`          TIME             DEFAULT NULL COMMENT '班次结束时间',
    `max_appointments`  INT     NOT NULL DEFAULT 5 COMMENT '该班次最大可接单数',
    `booked_count`      INT     NOT NULL DEFAULT 0 COMMENT '已接单数',
    `status`            TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1-可预约，0-已满/停诊',
    `remark`            VARCHAR(255)     DEFAULT NULL COMMENT '备注',
    `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`           TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_doctor_date` (`doctor_id`, `schedule_date`),
    KEY `idx_schedule_date` (`schedule_date`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='医护人员排班表';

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
-- =============================================================================
DROP TABLE IF EXISTS `exam_package_item`;
CREATE TABLE `exam_package_item`
(
    `id`          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `package_id`  BIGINT   NOT NULL COMMENT '体检套餐 ID',
    `item_id`     BIGINT   NOT NULL COMMENT '体检项目 ID',
    `quantity`    INT      NOT NULL DEFAULT 1 COMMENT '该项目在套餐中的数量',
    `is_required` TINYINT  NOT NULL DEFAULT 1 COMMENT '是否必做：1-必做，0-可选',
    `sort_order`  INT      NOT NULL DEFAULT 0 COMMENT '套餐内展示顺序',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    -- 注意：唯一键不包含 deleted 字段。
    -- 若写成 (package_id, item_id, deleted)，配合 MyBatis-Plus 的逻辑删除，
    -- 第二次软删除会与上一次的 deleted=1 记录冲突（Duplicate entry 'x-y-1'）。
    -- 关联表本身无需保留历史，实际删除由 Mapper 的物理删除完成。
    UNIQUE KEY `uk_package_item` (`package_id`, `item_id`),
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
    `appointment_no` VARCHAR(32)           DEFAULT NULL COMMENT '预约单号（冗余便于展示）',
    `from_status`    TINYINT      NOT NULL COMMENT '变更前状态',
    `to_status`      TINYINT      NOT NULL COMMENT '变更后状态',
    `action`         VARCHAR(32)  NOT NULL COMMENT '操作名称：提交/派单/接单/开始体检/提交报告/完成/取消',
    `operator_id`    BIGINT                DEFAULT NULL COMMENT '操作人 ID',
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
--     一次体检产生多条指标记录（血压、血糖、心率...），支持按时间查询趋势。
-- =============================================================================
DROP TABLE IF EXISTS `health_metric`;
CREATE TABLE `health_metric`
(
    `id`             BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `elderly_id`     BIGINT         NOT NULL COMMENT '老人 ID',
    `appointment_id` BIGINT                  DEFAULT NULL COMMENT '来源预约单 ID',
    `record_id`      BIGINT                  DEFAULT NULL COMMENT '来源体检报告 ID',
    `metric_code`    VARCHAR(32)    NOT NULL COMMENT '指标编码：BP_HIGH/BP_LOW/HEART_RATE/BLOOD_SUGAR/BMI/WEIGHT/TEMPERATURE/HEIGHT',
    `metric_name`    VARCHAR(32)    NOT NULL COMMENT '指标名称（冗余）',
    `metric_value`   DECIMAL(10, 2) NOT NULL COMMENT '指标值',
    `unit`           VARCHAR(16)             DEFAULT NULL COMMENT '单位',
    `normal_range`   VARCHAR(64)             DEFAULT NULL COMMENT '当次参考范围',
    `abnormal_level` TINYINT        NOT NULL DEFAULT 0 COMMENT '异常等级：0-正常，1-偏高，2-偏高较多，3-偏低',
    `measured_at`    DATETIME       NOT NULL COMMENT '测量时间',
    `doctor_id`      BIGINT                  DEFAULT NULL COMMENT '记录医生 ID',
    `remark`         VARCHAR(255)            DEFAULT NULL COMMENT '备注',
    `create_time`    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_elderly_metric` (`elderly_id`, `metric_code`),
    KEY `idx_measured_at` (`measured_at`),
    KEY `idx_record_id` (`record_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='健康指标跟踪表';

-- =============================================================================
-- 11. service_review 服务评价表
-- =============================================================================
DROP TABLE IF EXISTS `service_review`;
CREATE TABLE `service_review`
(
    `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `appointment_id`     BIGINT       NOT NULL COMMENT '关联预约单 ID（一单一评）',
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
    -- 一个预约只能有一条评价；唯一键同样不含 deleted，
    -- 避免逻辑删除后重复删除时的唯一键冲突。
    UNIQUE KEY `uk_appointment` (`appointment_id`),
    KEY `idx_doctor_id` (`doctor_id`),
    KEY `idx_elderly_id` (`elderly_id`),
    KEY `idx_overall_score` (`overall_score`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='服务评价表';

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
--  初始化数据
--  所有测试账号密码统一为：123456（BCrypt 加密存储）
-- =============================================================================

-- 用户：4 类角色各一个
INSERT INTO `sys_user` (`id`, `username`, `password`, `real_name`, `phone`, `role`, `community_id`, `status`, `remark`)
VALUES (1, 'admin', '$2a$10$7Ysw87KggHUOgegzNKaeKurqU0fhmuzHl7HSGlDuhqSdtdLXA1MJC', '系统管理员', '13800000000',
        'SYS_ADMIN', NULL, 1, '拥有全部权限'),
       (2, 'community', '$2a$10$7Ysw87KggHUOgegzNKaeKurqU0fhmuzHl7HSGlDuhqSdtdLXA1MJC', '王社区', '13800000002',
        'COMMUNITY_ADMIN', 1, 1, '幸福社区管理员'),
       (3, 'doctor', '$2a$10$7Ysw87KggHUOgegzNKaeKurqU0fhmuzHl7HSGlDuhqSdtdLXA1MJC', '李医生', '13800000003',
        'DOCTOR', 1, 1, '全科医生'),
       (4, 'elder', '$2a$10$7Ysw87KggHUOgegzNKaeKurqU0fhmuzHl7HSGlDuhqSdtdLXA1MJC', '张大爷', '13800000004',
        'ELDER', 1, 1, '老人/家属账号');

-- 老人档案
INSERT INTO `elderly` (`id`, `user_id`, `name`, `gender`, `birth_date`, `phone`, `address`, `community_id`,
                       `emergency_contact`, `emergency_phone`, `medical_history`, `mobility`)
VALUES (1, 4, '张大爷', 1, '1948-05-12', '13800000004', '幸福社区 3 号楼 201 室', 1, '张小明', '13900000004',
        '高血压（长期服药）', 1),
       (2, NULL, '刘奶奶', 2, '1952-09-20', '13800000005', '幸福社区 5 号楼 102 室', 1, '刘小丽', '13900000005',
        '糖尿病', 2);

-- 体检套餐
INSERT INTO `exam_package` (`id`, `package_name`, `package_code`, `description`, `items`, `price`, `duration`,
                            `target_crowd`, `status`)
VALUES (1, '老年人基础体检套餐', 'PKG_BASIC', '适合行动方便、无重大疾病的老年人常规体检',
        '身高体重,血压,心率,血糖,体温,心肺听诊', 199.00, 60, '65 岁以上自理老人', 1),
       (2, '慢病管理套餐', 'PKG_CHRONIC', '针对高血压、糖尿病等慢性病老人的专项随访体检',
        '基础项,血压监测,血糖监测,用药指导,心电图', 399.00, 90, '患有慢性病的老年人', 1),
       (3, '失能老人上门套餐', 'PKG_DISABLED', '为长期卧床、失能老人提供的全面上门护理体检',
        '基础项,压疮评估,肢体功能评估,营养评估,护理指导', 599.00, 120, '失能、半失能老人', 1);

-- 排班（今天与明天）
INSERT INTO `doctor_schedule` (`doctor_id`, `community_id`, `schedule_date`, `start_time`, `end_time`,
                               `max_appointments`, `booked_count`, `status`, `remark`)
VALUES (3, 1, CURDATE(), '08:30:00', '12:00:00', 5, 1, 1, '上午班'),
       (3, 1, CURDATE(), '14:00:00', '17:30:00', 5, 0, 1, '下午班'),
       (3, 1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), '08:30:00', '12:00:00', 5, 0, 1, '次日上午班');

-- 预约单示例
INSERT INTO `appointment` (`id`, `appointment_no`, `elderly_id`, `family_id`, `package_id`, `doctor_id`,
                           `appointment_time`, `address`, `contact_name`, `contact_phone`, `status`, `remark`,
                           `dispatch_time`)
VALUES (1, 'APT202501010001', 1, 4, 1, 3, DATE_ADD(NOW(), INTERVAL 1 DAY), '幸福社区 3 号楼 201 室', '张大爷',
        '13800000004', 1, '希望上午上门', NOW()),
       (2, 'APT202501010002', 2, NULL, 2, NULL, DATE_ADD(NOW(), INTERVAL 2 DAY), '幸福社区 5 号楼 102 室', '刘奶奶',
        '13800000005', 0, '老人行动不便，请安排有经验的医生', NULL);

-- 体检报告示例（对应已完成的预约，此处仅作数据示例）
INSERT INTO `health_record` (`appointment_id`, `elderly_id`, `doctor_id`, `report_no`, `height`, `weight`, `bmi`,
                             `blood_pressure_high`, `blood_pressure_low`, `heart_rate`, `blood_sugar`, `temperature`,
                             `conclusion`, `suggestion`, `abnormal_items`, `report_time`)
VALUES (1, 1, 3, 'RPT202501010001', 170.00, 68.50, 23.70, 145, 92, 78, 6.10, 36.50,
        '血压偏高，其余指标基本正常，属高血压 1 级。',
        '建议低盐低脂饮食，每日监测血压，按时服用降压药，两周后复查。',
        '收缩压偏高,舒张压偏高', NOW());

-- =============================================================================
--  执行完成后可验证：
--    SELECT id, username, real_name, role, status FROM sys_user;
--  登录测试账号（密码均为 123456）：
--    admin      —— 系统管理员
--    community  —— 社区管理员
--    doctor     —— 医护人员
--    elder      —— 老人/家属
-- =============================================================================

-- =============================================================================
--  扩展表初始化数据
-- =============================================================================

-- 体检项目字典
INSERT INTO `exam_item` (`id`, `item_code`, `item_name`, `item_category`, `unit`, `reference_range`,
                         `description`, `price`, `duration`, `need_fasting`, `status`, `sort_order`)
VALUES (1, 'HEIGHT', '身高', '基础检查', 'cm', '—', '测量身高，用于计算 BMI', 5.00, 3, 0, 1, 10),
       (2, 'WEIGHT', '体重', '基础检查', 'kg', '—', '测量体重，用于计算 BMI', 5.00, 3, 1, 1, 20),
       (3, 'BP', '血压测量', '基础检查', 'mmHg', '收缩压 90-139 / 舒张压 60-89', '测量收缩压与舒张压', 10.00, 5, 0, 1, 30),
       (4, 'HR', '心率检测', '功能检查', '次/分', '60-100', '听诊或设备测量心率', 10.00, 5, 0, 1, 40),
       (5, 'TEMP', '体温测量', '基础检查', '℃', '36.0-37.2', '测量体温，筛查发热', 5.00, 3, 0, 1, 50),
       (6, 'GLU', '血糖检测', '化验', 'mmol/L', '空腹 3.9-6.1', '指尖血或静脉血检测血糖', 30.00, 10, 1, 1, 60),
       (7, 'BMI', '体重指数 BMI', '基础检查', '—', '18.5-23.9', '由身高体重自动计算', 0.00, 1, 0, 1, 70),
       (8, 'ECG', '心电图', '功能检查', '—', '窦性心律', '十二导联心电图检查', 80.00, 15, 0, 1, 80),
       (9, 'LUNG', '心肺听诊', '基础检查', '—', '呼吸音清', '听诊心肺，筛查异常', 20.00, 8, 0, 1, 90),
       (10, 'PRESSURE_SORE', '压疮评估', '基础检查', '—', '无压疮', '评估长期卧床老人皮肤状况', 40.00, 10, 0, 1, 100),
       (11, 'LIMB', '肢体功能评估', '功能检查', '—', '活动自如', '评估肢体活动能力与肌力', 50.00, 15, 0, 1, 110),
       (12, 'NUTRITION', '营养评估', '基础检查', '—', '营养良好', '评估营养状况与膳食风险', 40.00, 10, 0, 1, 120),
       (13, 'TCM', '中医体质辨识', '中医体质', '—', '平和质', '中医九种体质辨识与调理建议', 60.00, 20, 0, 1, 130);

-- 套餐-项目关联（真实多对多）
-- 套餐 1：老年人基础体检套餐
INSERT INTO `exam_package_item` (`package_id`, `item_id`, `quantity`, `is_required`, `sort_order`)
VALUES (1, 1, 1, 1, 10),
       (1, 2, 1, 1, 20),
       (1, 3, 1, 1, 30),
       (1, 4, 1, 1, 40),
       (1, 6, 1, 1, 50),
       (1, 5, 1, 1, 60),
       (1, 9, 1, 1, 70),
       -- 套餐 2：慢病管理套餐（含基础项 + 专项）
       (2, 1, 1, 1, 10),
       (2, 2, 1, 1, 20),
       (2, 3, 2, 1, 30),
       (2, 6, 2, 1, 40),
       (2, 4, 1, 1, 50),
       (2, 8, 1, 1, 60),
       (2, 12, 1, 0, 70),
       -- 套餐 3：失能老人上门套餐
       (3, 1, 1, 1, 10),
       (3, 2, 1, 1, 20),
       (3, 3, 1, 1, 30),
       (3, 10, 1, 1, 40),
       (3, 11, 1, 1, 50),
       (3, 12, 1, 1, 60),
       (3, 13, 1, 0, 70);

-- 预约状态日志（回溯种子数据的流转轨迹）
INSERT INTO `appointment_log` (`appointment_id`, `appointment_no`, `from_status`, `to_status`, `action`,
                               `operator_id`, `operator_name`, `operator_role`, `remark`, `create_time`)
VALUES (1, 'APT202501010001', 0, 0, '提交', 4, '张大爷', 'ELDER', '老人提交预约', DATE_SUB(NOW(), INTERVAL 2 DAY)),
       (1, 'APT202501010001', 0, 1, '派单', 2, '王社区', 'COMMUNITY_ADMIN', '指派给李医生', DATE_SUB(NOW(), INTERVAL 1 DAY)),
       (2, 'APT202501010002', 0, 0, '提交', 4, '张大爷', 'ELDER', '家属代老人提交预约', DATE_SUB(NOW(), INTERVAL 1 DAY));

-- 健康指标（来自种子体检报告，供趋势图演示）
INSERT INTO `health_metric` (`elderly_id`, `appointment_id`, `record_id`, `metric_code`, `metric_name`,
                             `metric_value`, `unit`, `normal_range`, `abnormal_level`, `measured_at`, `doctor_id`, `remark`)
VALUES (1, 1, 1, 'HEIGHT', '身高', 170.00, 'cm', '—', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       (1, 1, 1, 'WEIGHT', '体重', 68.50, 'kg', '—', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       (1, 1, 1, 'BMI', '体重指数', 23.70, '—', '18.5-23.9', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       (1, 1, 1, 'BP_HIGH', '收缩压', 145.00, 'mmHg', '90-139', 1, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, '偏高'),
       (1, 1, 1, 'BP_LOW', '舒张压', 92.00, 'mmHg', '60-89', 1, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, '偏高'),
       (1, 1, 1, 'HEART_RATE', '心率', 78.00, '次/分', '60-100', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       (1, 1, 1, 'BLOOD_SUGAR', '血糖', 6.10, 'mmol/L', '3.9-6.1', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       (1, 1, 1, 'TEMPERATURE', '体温', 36.50, '℃', '36.0-37.2', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 3, NULL),
       -- 更早一次的历史数据，用于演示趋势对比
       (1, NULL, NULL, 'BP_HIGH', '收缩压', 152.00, 'mmHg', '90-139', 2, DATE_SUB(NOW(), INTERVAL 90 DAY), 3, '偏高较多'),
       (1, NULL, NULL, 'BP_LOW', '舒张压', 96.00, 'mmHg', '60-89', 2, DATE_SUB(NOW(), INTERVAL 90 DAY), 3, '偏高较多'),
       (1, NULL, NULL, 'BLOOD_SUGAR', '血糖', 6.80, 'mmol/L', '3.9-6.1', 1, DATE_SUB(NOW(), INTERVAL 90 DAY), 3, '偏高'),
       (1, NULL, NULL, 'HEART_RATE', '心率', 82.00, '次/分', '60-100', 0, DATE_SUB(NOW(), INTERVAL 90 DAY), 3, NULL),
       (2, NULL, NULL, 'BP_HIGH', '收缩压', 128.00, 'mmHg', '90-139', 0, DATE_SUB(NOW(), INTERVAL 60 DAY), 3, NULL),
       (2, NULL, NULL, 'BLOOD_SUGAR', '血糖', 7.40, 'mmol/L', '3.9-6.1', 1, DATE_SUB(NOW(), INTERVAL 60 DAY), 3, '偏高');

-- 服务评价示例
INSERT INTO `service_review` (`appointment_id`, `appointment_no`, `elderly_id`, `doctor_id`, `reviewer_id`,
                              `reviewer_name`, `overall_score`, `attitude_score`, `professional_score`,
                              `punctuality_score`, `content`, `is_anonymous`, `reply_content`, `reply_time`, `reply_by`)
VALUES (1, 'APT202501010001', 1, 3, 4, '张大爷', 5, 5, 5, 4,
        '李医生上门很准时，讲解很耐心，还指导了降压药的服用方法，非常满意。',
        0, '感谢您的认可，后续记得按时测量血压，有问题随时联系社区。', DATE_SUB(NOW(), INTERVAL 1 DAY), 2);
