import { DatabaseSync } from 'node:sqlite'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const dataDir = path.join(__dirname, '..', 'data')
const dbPath = path.join(dataDir, 'noteai.db')

if (!fs.existsSync(dataDir)) {
  fs.mkdirSync(dataDir, { recursive: true })
}

// Node 24+ 内置 sqlite，避免 better-sqlite3 在本机缺 VS 编译工具时无法启动
const db = new DatabaseSync(dbPath)
db.exec('PRAGMA journal_mode = WAL')
db.exec('PRAGMA foreign_keys = ON')

function tableColumns(table) {
  return db.prepare(`PRAGMA table_info(${table})`).all().map((c) => c.name)
}

function migrateUsersStatus() {
  const cols = tableColumns('users')
  if (!cols.includes('status')) {
    db.exec(`ALTER TABLE users ADD COLUMN status TEXT NOT NULL DEFAULT 'normal'`)
  }
}

function migrateNotesStatusConstraint() {
  // 旧库 CHECK 仅允许 draft/published，管理端审核需要 pending/rejected
  const row = db
    .prepare(`SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'notes'`)
    .get()
  if (!row?.sql) return
  if (row.sql.includes("'pending'") && row.sql.includes("'rejected'")) return

  db.exec('PRAGMA foreign_keys = OFF')
  db.exec(`
    CREATE TABLE notes_new (
      id TEXT PRIMARY KEY,
      title TEXT NOT NULL,
      summary TEXT NOT NULL DEFAULT '',
      cover TEXT NOT NULL DEFAULT '',
      content TEXT NOT NULL DEFAULT '',
      author_id TEXT NOT NULL REFERENCES users(id),
      subject_id TEXT NOT NULL REFERENCES categories(id),
      topic_id TEXT NOT NULL REFERENCES categories(id),
      is_public INTEGER NOT NULL DEFAULT 1,
      status TEXT NOT NULL CHECK (status IN ('draft', 'published', 'pending', 'rejected')) DEFAULT 'published',
      likes INTEGER NOT NULL DEFAULT 0,
      favorites INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL,
      updated_at TEXT NOT NULL
    );
    INSERT INTO notes_new
      SELECT id, title, summary, cover, content, author_id, subject_id, topic_id,
             is_public, status, likes, favorites, created_at, updated_at
      FROM notes;
    DROP TABLE notes;
    ALTER TABLE notes_new RENAME TO notes;
  `)
  db.exec('PRAGMA foreign_keys = ON')
}

export function initSchema() {
  db.exec(`
    CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      username TEXT NOT NULL UNIQUE,
      password_hash TEXT NOT NULL,
      nickname TEXT NOT NULL,
      avatar TEXT NOT NULL,
      role TEXT NOT NULL CHECK (role IN ('student', 'admin')),
      status TEXT NOT NULL DEFAULT 'normal' CHECK (status IN ('normal', 'disabled')),
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS categories (
      id TEXT PRIMARY KEY,
      name TEXT NOT NULL,
      description TEXT NOT NULL DEFAULT '',
      color TEXT NOT NULL DEFAULT '#1677ff',
      parent_id TEXT REFERENCES categories(id) ON DELETE RESTRICT,
      created_at TEXT NOT NULL
    );

    CREATE UNIQUE INDEX IF NOT EXISTS idx_categories_name_parent
      ON categories(name, IFNULL(parent_id, ''));

    CREATE TABLE IF NOT EXISTS notes (
      id TEXT PRIMARY KEY,
      title TEXT NOT NULL,
      summary TEXT NOT NULL DEFAULT '',
      cover TEXT NOT NULL DEFAULT '',
      content TEXT NOT NULL DEFAULT '',
      author_id TEXT NOT NULL REFERENCES users(id),
      subject_id TEXT NOT NULL REFERENCES categories(id),
      topic_id TEXT NOT NULL REFERENCES categories(id),
      is_public INTEGER NOT NULL DEFAULT 1,
      status TEXT NOT NULL CHECK (status IN ('draft', 'published', 'pending', 'rejected')) DEFAULT 'published',
      likes INTEGER NOT NULL DEFAULT 0,
      favorites INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL,
      updated_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS tags (
      id TEXT PRIMARY KEY,
      name TEXT NOT NULL UNIQUE
    );

    CREATE TABLE IF NOT EXISTS note_tags (
      note_id TEXT NOT NULL REFERENCES notes(id) ON DELETE CASCADE,
      tag_id TEXT NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
      PRIMARY KEY (note_id, tag_id)
    );
  `)

  migrateUsersStatus()
  migrateNotesStatusConstraint()
}

export default db
