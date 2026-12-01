import { spawnSync } from 'node:child_process'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import db, { initSchema } from './db.js'

initSchema()
const count = db.prepare('SELECT COUNT(*) AS c FROM users').get().c
if (count === 0) {
  const __dirname = path.dirname(fileURLToPath(import.meta.url))
  console.log('[boot] Empty database, running seed...')
  const result = spawnSync(process.execPath, [path.join(__dirname, 'seed.js')], {
    stdio: 'inherit',
  })
  if (result.status !== 0) {
    console.error('[boot] Seed failed')
    process.exit(1)
  }
}
