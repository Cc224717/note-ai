import cors from 'cors'
import express from 'express'
import db, { initSchema } from './db.js'
import adminRoutes from './routes/admin.js'
import authRoutes from './routes/auth.js'
import categoryRoutes from './routes/categories.js'
import graphRoutes from './routes/graph.js'
import noteRoutes from './routes/notes.js'
import { ok } from './utils.js'
import './seed-on-boot.js'

const app = express()
const PORT = Number(process.env.PORT) || 3001

initSchema()

app.use(cors())
app.use(express.json({ limit: '2mb' }))

app.get('/api/health', (_req, res) => {
  const users = db.prepare('SELECT COUNT(*) AS c FROM users').get().c
  const notes = db.prepare('SELECT COUNT(*) AS c FROM notes').get().c
  const categories = db.prepare('SELECT COUNT(*) AS c FROM categories').get().c
  res.json(ok({ status: 'up', users, notes, categories }))
})

app.use('/api/auth', authRoutes)
app.use('/api/categories', categoryRoutes)
app.use('/api/notes', noteRoutes)
app.use('/api/graph', graphRoutes)
app.use('/api/admin', adminRoutes)

app.use((err, _req, res, _next) => {
  console.error(err)
  res.status(500).json({ code: 1, message: err.message || '服务器错误', data: null })
})

app.listen(PORT, () => {
  console.log(`[NoteAI API] http://localhost:${PORT}`)
  console.log(`[NoteAI API] health: http://localhost:${PORT}/api/health`)
})
