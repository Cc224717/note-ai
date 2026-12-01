-- 若库已存在，可单独执行本脚本补字段
USE note_ai;
ALTER TABLE users ADD COLUMN IF NOT EXISTS status VARCHAR(16) NOT NULL DEFAULT 'normal';
