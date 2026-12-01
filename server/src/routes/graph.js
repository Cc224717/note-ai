import { Router } from 'express'
import db from '../db.js'
import { fail, ok } from '../utils.js'
import { buildGraphFromNote, buildGraphFromNotes } from '../services/noteGraphBuilder.js'

const router = Router()

function getTags(noteId) {
  return db
    .prepare(
      `
      SELECT t.name FROM tags t
      INNER JOIN note_tags nt ON nt.tag_id = t.id
      WHERE nt.note_id = ?
      ORDER BY t.name
    `,
    )
    .all(noteId)
    .map((r) => r.name)
}

function loadNoteRow(id) {
  return db
    .prepare(
      `
      SELECT
        n.id,
        n.title,
        n.summary,
        n.content,
        s.name AS subject_name,
        t.name AS topic_name,
        n.topic_id,
        n.subject_id
      FROM notes n
      LEFT JOIN categories s ON s.id = n.subject_id
      LEFT JOIN categories t ON t.id = n.topic_id
      WHERE n.id = ? AND n.status = 'published'
    `,
    )
    .get(id)
}

function toBuilderNote(row) {
  return {
    noteId: row.id,
    title: row.title,
    summary: row.summary,
    content: row.content,
    subject: row.subject_name,
    topic: row.topic_name,
    tags: getTags(row.id),
  }
}

function buildByNoteId(noteId) {
  const row = loadNoteRow(noteId)
  if (!row) return { error: '笔记不存在或未发布', status: 404 }
  return { data: buildGraphFromNote(toBuilderNote(row)) }
}

function buildByTopicId(topicId) {
  const topic = db.prepare('SELECT id, name FROM categories WHERE id = ?').get(topicId)
  if (!topic) return { error: '细分主题不存在', status: 404 }

  const rows = db
    .prepare(
      `
      SELECT
        n.id,
        n.title,
        n.summary,
        n.content,
        s.name AS subject_name,
        t.name AS topic_name
      FROM notes n
      LEFT JOIN categories s ON s.id = n.subject_id
      LEFT JOIN categories t ON t.id = n.topic_id
      WHERE n.topic_id = ? AND n.status = 'published'
      ORDER BY n.updated_at DESC
      LIMIT 12
    `,
    )
    .all(topicId)

  if (!rows.length) return { error: '该主题下暂无已发布笔记', status: 400 }

  return {
    data: buildGraphFromNotes(
      rows.map((r) => toBuilderNote(r)),
      topic.name,
    ),
  }
}

function buildDefault() {
  const latest = db
    .prepare(
      `
      SELECT
        n.id,
        n.title,
        n.summary,
        n.content,
        s.name AS subject_name,
        t.name AS topic_name
      FROM notes n
      LEFT JOIN categories s ON s.id = n.subject_id
      LEFT JOIN categories t ON t.id = n.topic_id
      WHERE n.status = 'published'
      ORDER BY n.updated_at DESC
      LIMIT 1
    `,
    )
    .get()

  if (!latest) return { error: '暂无已发布笔记，无法生成图谱', status: 400 }
  return { data: buildGraphFromNote(toBuilderNote(latest)) }
}

function respondGraph(res, result) {
  if (result.error) return res.status(result.status || 400).json(fail(result.error))
  return res.json(ok(result.data))
}

/** 可选笔记列表（供图谱页选择） */
router.get('/notes', (_req, res) => {
  const rows = db
    .prepare(
      `
      SELECT
        n.id,
        n.title,
        n.summary,
        s.name AS subject,
        t.name AS topic,
        n.subject_id AS subjectId,
        n.topic_id AS topicId,
        n.updated_at AS updatedAt
      FROM notes n
      LEFT JOIN categories s ON s.id = n.subject_id
      LEFT JOIN categories t ON t.id = n.topic_id
      WHERE n.status = 'published'
      ORDER BY n.updated_at DESC
      LIMIT 200
    `,
    )
    .all()

  return res.json(
    ok(
      rows.map((r) => ({
        id: r.id,
        title: r.title,
        summary: r.summary,
        subject: r.subject,
        topic: r.topic,
        subjectId: r.subjectId,
        topicId: r.topicId,
        updatedAt: r.updatedAt,
        tags: getTags(r.id),
      })),
    ),
  )
})

/**
 * 生成知识点图谱
 * query: noteId | topicId（优先 noteId）
 */
router.get('/', (req, res) => {
  const noteId = String(req.query.noteId || '').trim()
  const topicId = String(req.query.topicId || '').trim()

  if (noteId) return respondGraph(res, buildByNoteId(noteId))
  if (topicId) return respondGraph(res, buildByTopicId(topicId))
  return respondGraph(res, buildDefault())
})

/** 重新生成 */
router.post('/regenerate', (req, res) => {
  const noteId = String(req.body?.noteId || '').trim()
  const topicId = String(req.body?.topicId || '').trim()

  if (noteId) return respondGraph(res, buildByNoteId(noteId))
  if (topicId) return respondGraph(res, buildByTopicId(topicId))
  return res.status(400).json(fail('请指定 noteId 或 topicId'))
})

export default router
