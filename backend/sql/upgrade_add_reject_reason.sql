-- 若库已存在，可单独执行本脚本补字段（驳回 / 下架理由）
-- MySQL 5.7 / 部分 8.0 不支持 ADD COLUMN IF NOT EXISTS，重复执行会报 Duplicate column
USE note_ai;
ALTER TABLE notes ADD COLUMN reject_reason VARCHAR(500) NULL COMMENT '驳回或下架理由';
