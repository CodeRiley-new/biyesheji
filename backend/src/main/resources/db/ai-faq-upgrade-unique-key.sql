-- =============================================================================
--  AI 助手 FAQ 向量表唯一键升级脚本
--
--  说明：
--    * 仅已有旧库（ai_faq_embedding 的唯一键为 uk_faq_chunk(faq_id, chunk_no)）执行一次；
--    * 新库直接执行 backend/src/main/resources/db/ai-faq.sql 即可，无需执行本文件；
--    * 升级后唯一键包含 embedding_model，支持不同 Embedding 模型的向量共存，
--      与 MysqlFaqVectorStore.replaceAll 只替换当前模型向量的逻辑保持一致。
--
--  执行方式：
--    mysql -uroot -p < backend/src/main/resources/db/ai-faq-upgrade-unique-key.sql
-- =============================================================================

USE `elder_health_exam`;
SET NAMES utf8mb4;

ALTER TABLE `ai_faq_embedding`
    DROP INDEX `uk_faq_chunk`,
    ADD UNIQUE KEY `uk_faq_chunk_model` (`faq_id`, `chunk_no`, `embedding_model`);
