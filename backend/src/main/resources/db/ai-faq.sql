-- =============================================================================
--  老年社区上门体检预约管理系统 —— AI 助手 FAQ 知识库与向量表
--
--  说明：
--    * 独立于 init.sql / init-extend.sql / ai-assistant.sql；
--    * 全部使用 CREATE TABLE IF NOT EXISTS，不会修改或删除已有表；
--    * 向量以 JSON 浮点数组保存在 ai_faq_embedding.embedding（LONGTEXT）中，
--      由 Java 侧计算余弦相似度，不依赖外部向量数据库。
--
--  执行方式：
--    mysql -uroot -p < backend/src/main/resources/db/ai-faq.sql
-- =============================================================================

USE `elder_health_exam`;
SET NAMES utf8mb4;

-- =============================================================================
-- 1. ai_faq FAQ 表
-- =============================================================================
CREATE TABLE IF NOT EXISTS `ai_faq`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `question`    VARCHAR(500) NOT NULL COMMENT '问题',
    `answer`      TEXT         NOT NULL COMMENT '答案',
    `category`    VARCHAR(64)           DEFAULT '通用' COMMENT '分类',
    `enabled`     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用：1-启用，0-停用',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_category` (`category`),
    KEY `idx_enabled` (`enabled`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 助手 FAQ 知识库表';

-- =============================================================================
-- 2. ai_faq_embedding FAQ 向量表
-- =============================================================================
CREATE TABLE IF NOT EXISTS `ai_faq_embedding`
(
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `faq_id`          BIGINT       NOT NULL COMMENT '关联 FAQ ID',
    `chunk_no`        INT          NOT NULL DEFAULT 0 COMMENT '分段序号',
    `chunk_text`      TEXT         NOT NULL COMMENT '参与向量化的文本',
    `embedding`       LONGTEXT     NOT NULL COMMENT '向量 JSON 浮点数组',
    `embedding_model` VARCHAR(128) NOT NULL COMMENT '向量模型名称',
    `dimension`       INT          NOT NULL COMMENT '向量维度',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_faq_chunk_model` (`faq_id`, `chunk_no`, `embedding_model`),
    KEY `idx_embedding_model` (`embedding_model`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 助手 FAQ 向量表';

-- =============================================================================
-- 初始化 FAQ（INSERT ... WHERE NOT EXISTS，可重复执行）
-- =============================================================================
INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '体检套餐有哪些？怎么选？',
       '系统提供多种面向老年人的上门体检套餐，例如基础体检套餐、慢病管理套餐、失能老人上门套餐等。您可以在“体检套餐”页面查看每个套餐的适用人群、包含项目和当前价格，也可以直接询问预约助手有哪些启用中的套餐。具体套餐与价格请以系统页面展示为准，如果您不确定怎么选，请联系社区管理员或医生咨询。',
       '体检套餐', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '体检套餐有哪些？怎么选？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '如何预约上门体检？',
       '老人或家属账号登录后，可以在“预约管理”页面提交预约，也可以使用“预约助手”用对话方式预约。需要确认老人档案、体检套餐、上门时间、上门地址、联系人和联系电话。提交后预约状态为“待派单”，等待社区管理员分配医护人员。使用助手预约时，系统会先生成待确认的预约卡片，您核对无误并点击确认后才会真正提交。',
       '预约', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '如何预约上门体检？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '如何取消预约？',
       '老人或家属账号只能取消状态为“待派单”的、自己提交的预约；可以在“预约管理”页面取消，也可以让预约助手生成取消确认卡片，核对后点击确认。如果预约已经“已派单”“已接单”或“体检中”，不能自行取消，请联系社区管理员处理。已完成或已取消的预约不能再重复取消。医护人员账号不能取消预约。',
       '预约', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '如何取消预约？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '如何修改预约？',
       '只有状态为“待派单”的自己提交的预约可以修改。老人或家属可以在“预约管理”页面修改，也可以让预约助手准备修改，核对修改前后的内容后点击确认。可修改的内容包括套餐、上门时间、地址、联系人、联系电话和备注；新的上门时间必须晚于当前时间，并且该时间需要有可接单的医护人员排班；新套餐必须存在且处于启用状态。已经派单或进入后续状态的预约，请联系社区管理员处理。',
       '预约', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '如何修改预约？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '待派单和已派单有什么区别？',
       '“待派单”表示您已经提交预约，但社区管理员还没有分配医护人员，此时老人或家属可以自行修改或取消。“已派单”表示社区管理员已经指派了医护人员，之后医护人员还可以接单、开始体检和完成体检。派单时管理员需要确认该医护人员在预约时间有可用排班且剩余名额充足，因此助手不能向您承诺一定会派给某位医生。',
       '预约', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '待派单和已派单有什么区别？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '上门体检需要准备什么？',
       '建议提前整理好老人档案中的既往病史、过敏史和目前用药情况，方便医护人员上门前了解。确保预约地址准确、有人在家接待，并准备好联系电话。如果套餐中包含需要空腹的项目，请按项目提示提前准备。患有慢性病或长期服药的老人不要自行停药或改变用药，是否空腹或如何用药请提前咨询医生。',
       '体检准备', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '上门体检需要准备什么？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '空腹、饮食、用药等注意事项有哪些？',
       '不同体检项目对空腹和饮食的要求不同，例如血糖等项目通常需要空腹，具体请以套餐内项目的提示和医护人员交代为准。体检当天是否需要空腹、能否喝水、常用药是否照常服用，请提前咨询医生或社区管理员。不要因为体检自行停用降压药等长期用药。本系统不提供诊断和用药指导。',
       '体检准备', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '空腹、饮食、用药等注意事项有哪些？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '如何查看健康趋势？',
       '老人或家属账号可以在“健康趋势”页面选择自己名下的老人档案，查看血压、血糖、心率、体重指数等指标的历史变化。预约助手也可以根据您提供的老人档案编号展示指标摘要，但只描述系统记录到的数值和变化趋势，不做疾病诊断。如果指标异常或异常次数较多，请及时咨询医生。',
       '健康数据', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '如何查看健康趋势？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '语音输入怎么用？',
       '助手的输入框旁提供麦克风按钮，使用浏览器自带的语音识别功能。建议使用 Chrome 或 Edge 浏览器，并允许浏览器访问麦克风。点击麦克风开始说话，再次点击停止；识别结果只会填入输入框，不会自动发送，您可以先修改文字，再点击发送。语音功能通常需要网络，且浏览器要求在 localhost 或 HTTPS 环境下使用。本系统不会保存录音文件。',
       '使用帮助', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '语音输入怎么用？');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '隐私与数据使用说明',
       '系统按登录账号控制数据访问权限：老人或家属只能查看自己名下的老人档案、预约和健康数据；身份证号等敏感信息会对非系统管理员脱敏展示。AI 助手只使用当前登录用户有权访问的数据，工具调用会做脱敏与截断审计，日志中不会记录完整手机号和密钥。语音输入仅使用浏览器识别结果填入输入框，不上传、不保存音频。',
       '使用帮助', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '隐私与数据使用说明');

INSERT INTO `ai_faq` (`question`, `answer`, `category`, `enabled`)
SELECT '预约时间冲突或没有可预约时段怎么办？',
       '同一老人在同一时间不能存在未完成的预约，如果时间冲突，请更换上门时间。可预约时间必须晚于当前时间，并且落在医护人员可用排班的时间段内且还有剩余名额。如果查询不到可用时段，可能是还没有排班或名额已满，请联系社区管理员安排或稍后再试。',
       '预约', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `ai_faq` WHERE `question` = '预约时间冲突或没有可预约时段怎么办？');
