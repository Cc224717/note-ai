-- NoteAI MySQL 初始化脚本（在 IDEA Database / Navicat / 命令行执行）
CREATE DATABASE IF NOT EXISTS note_ai DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE note_ai;

DROP TABLE IF EXISTS operation_logs;
DROP TABLE IF EXISTS note_tags;
DROP TABLE IF EXISTS notes;
DROP TABLE IF EXISTS tags;
DROP TABLE IF EXISTS categories;
DROP TABLE IF EXISTS users;

CREATE TABLE users (
  id VARCHAR(64) PRIMARY KEY,
  username VARCHAR(64) NOT NULL UNIQUE,
  password_hash VARCHAR(128) NOT NULL,
  nickname VARCHAR(64) NOT NULL,
  avatar VARCHAR(255) NOT NULL,
  role VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'normal',
  created_at VARCHAR(32) NOT NULL
);

CREATE TABLE categories (
  id VARCHAR(64) PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(255) NOT NULL DEFAULT '',
  color VARCHAR(32) NOT NULL DEFAULT '#1677ff',
  parent_id VARCHAR(64) NULL,
  created_at VARCHAR(32) NOT NULL,
  CONSTRAINT fk_cat_parent FOREIGN KEY (parent_id) REFERENCES categories(id)
);

CREATE TABLE notes (
  id VARCHAR(64) PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  summary VARCHAR(500) NOT NULL DEFAULT '',
  cover VARCHAR(512) NOT NULL DEFAULT '',
  content MEDIUMTEXT NOT NULL,
  author_id VARCHAR(64) NOT NULL,
  subject_id VARCHAR(64) NOT NULL,
  topic_id VARCHAR(64) NOT NULL,
  is_public TINYINT NOT NULL DEFAULT 1,
  -- draft / pending / published / rejected / offline
  status VARCHAR(16) NOT NULL DEFAULT 'published',
  reject_reason VARCHAR(500) NULL COMMENT '驳回或下架理由',
  likes INT NOT NULL DEFAULT 0,
  favorites INT NOT NULL DEFAULT 0,
  created_at VARCHAR(32) NOT NULL,
  updated_at VARCHAR(32) NOT NULL,
  CONSTRAINT fk_note_author FOREIGN KEY (author_id) REFERENCES users(id),
  CONSTRAINT fk_note_subject FOREIGN KEY (subject_id) REFERENCES categories(id),
  CONSTRAINT fk_note_topic FOREIGN KEY (topic_id) REFERENCES categories(id)
);

CREATE TABLE tags (
  id VARCHAR(64) PRIMARY KEY,
  name VARCHAR(64) NOT NULL UNIQUE
);

CREATE TABLE note_tags (
  note_id VARCHAR(64) NOT NULL,
  tag_id VARCHAR(64) NOT NULL,
  PRIMARY KEY (note_id, tag_id),
  CONSTRAINT fk_nt_note FOREIGN KEY (note_id) REFERENCES notes(id) ON DELETE CASCADE,
  CONSTRAINT fk_nt_tag FOREIGN KEY (tag_id) REFERENCES tags(id) ON DELETE CASCADE
);

CREATE TABLE note_likes (
  note_id VARCHAR(64) NOT NULL,
  user_id VARCHAR(64) NOT NULL,
  created_at VARCHAR(32) NOT NULL,
  PRIMARY KEY (note_id, user_id),
  CONSTRAINT fk_nl_note FOREIGN KEY (note_id) REFERENCES notes(id) ON DELETE CASCADE,
  CONSTRAINT fk_nl_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE note_favorites (
  note_id VARCHAR(64) NOT NULL,
  user_id VARCHAR(64) NOT NULL,
  created_at VARCHAR(32) NOT NULL,
  PRIMARY KEY (note_id, user_id),
  CONSTRAINT fk_nf_note FOREIGN KEY (note_id) REFERENCES notes(id) ON DELETE CASCADE,
  CONSTRAINT fk_nf_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 操作日志表（日志模块）：记录每一次操作的 谁/何时/何处/做了什么/结果/耗时
CREATE TABLE operation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  trace_id VARCHAR(64) NULL COMMENT '链路ID，可与 logs/*.log 关联',
  user_id VARCHAR(64) NULL,
  username VARCHAR(64) NOT NULL DEFAULT 'anonymous',
  role VARCHAR(16) NULL,
  module VARCHAR(64) NOT NULL DEFAULT '',
  action VARCHAR(255) NOT NULL DEFAULT '',
  op_type VARCHAR(16) NOT NULL DEFAULT 'OTHER',
  http_method VARCHAR(10) NULL,
  uri VARCHAR(500) NULL,
  query_string VARCHAR(1000) NULL,
  target_id VARCHAR(200) NULL,
  handler VARCHAR(255) NULL,
  params TEXT NULL,
  result_summary VARCHAR(500) NULL,
  success TINYINT NOT NULL DEFAULT 1,
  result_code INT NULL,
  error_message VARCHAR(1000) NULL,
  error_stack TEXT NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(500) NULL,
  cost_ms BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  INDEX idx_ol_created (created_at),
  INDEX idx_ol_user (user_id),
  INDEX idx_ol_username (username),
  INDEX idx_ol_module (module),
  INDEX idx_ol_type (op_type),
  INDEX idx_ol_success (success),
  INDEX idx_ol_trace (trace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作日志';
-- 密码均为 123456 的 SHA-256
INSERT INTO users (id, username, password_hash, nickname, avatar, role, status, created_at) VALUES
('u-admin', 'admin', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '管理员',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=admin', 'admin', 'normal', '2025-01-01T00:00:00.000Z'),
('u-alice', 'alice', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', 'Alice',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice', 'student', 'normal', '2025-01-01T00:00:00.000Z');

INSERT INTO categories (id, name, description, color, parent_id, created_at) VALUES
('sub-cs', '计算机', '编程、系统、网络与数据相关', '#1677ff', NULL, '2025-01-01T00:00:00.000Z'),
('top-cs-ds', '数据结构', '线性表、树、图等', '#1677ff', 'sub-cs', '2025-01-01T00:00:00.000Z'),
('top-cs-os', '操作系统', '进程、内存与调度', '#3b82f6', 'sub-cs', '2025-01-01T00:00:00.000Z'),
('sub-math', '数学', '高数、线代与概率统计', '#6d28d9', NULL, '2025-01-01T00:00:00.000Z'),
('top-math-calc', '高等数学', '极限、导数与积分', '#6d28d9', 'sub-math', '2025-01-01T00:00:00.000Z');

INSERT INTO notes (id, title, summary, cover, content, author_id, subject_id, topic_id,
                   is_public, status, likes, favorites, created_at, updated_at) VALUES
('note-1', '数据结构入门：线性表与链表（#1）',
 '梳理线性表与链表的基本操作。',
 'https://placehold.co/600x360/409EFF/ffffff?text=链表',
 '# 数据结构入门\n\n线性表与链表要点。',
 'u-alice', 'sub-cs', 'top-cs-ds', 1, 'published', 36, 12,
 '2025-01-10T00:00:00.000Z', '2025-01-10T00:00:00.000Z'),
('note-2', '待审核：红黑树核心思想',
 '红黑树平衡性质与旋转。',
 'https://placehold.co/600x360/E6A23C/ffffff?text=RBT',
 '# 红黑树\n\n待管理员审核的示例笔记。',
 'u-alice', 'sub-cs', 'top-cs-ds', 1, 'pending', 0, 0,
 '2025-01-11T00:00:00.000Z', '2025-01-11T00:00:00.000Z');

INSERT INTO tags (id, name) VALUES ('tag-1', '链表'), ('tag-2', '指针');
INSERT INTO note_tags (note_id, tag_id) VALUES ('note-1', 'tag-1'), ('note-1', 'tag-2');

-- 更丰富的演示数据（4 名学生 × 5 篇计算机向详细笔记）请再执行：
--   sql/seed_demo_users_notes.sql
