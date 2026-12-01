import { chromium } from 'playwright'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const out = path.join(__dirname, '_graph_result.png')
const outCard = path.join(__dirname, '_graph_card.png')

const browser = await chromium.launch({ headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })

try {
  await page.goto('http://localhost:5173/#/login', { waitUntil: 'domcontentloaded', timeout: 30000 })
  await page.waitForTimeout(800)

  if (page.url().includes('/login')) {
    await page.getByPlaceholder('账号').fill('alice')
    await page.getByPlaceholder('密码').fill('123456')
    await page.getByRole('button', { name: '登录' }).click()
    await page.waitForTimeout(1500)
  }

  await page.goto('http://localhost:5173/#/graph?noteId=note-1', {
    waitUntil: 'domcontentloaded',
    timeout: 30000,
  })
  await page.waitForTimeout(2500)

  await page.getByRole('button', { name: '重新生成' }).click()
  await page.getByText('图谱已按当前笔记重新生成').waitFor({ timeout: 10000 }).catch(() => {})
  await page.waitForTimeout(2000)
  await page.screenshot({ path: out, fullPage: true })

  // click SVG node labeled 链表
  const hit = page.locator('svg g.node').filter({ has: page.locator('text', { hasText: '链表' }) }).first()
  if (await hit.count()) {
    await hit.click({ force: true })
    await page.waitForTimeout(1000)
  }
  await page.screenshot({ path: outCard, fullPage: true })

  const card = page.locator('.node-card')
  const cardText = (await card.count()) ? await card.innerText() : '(no card)'
  console.log('screenshot:', out)
  console.log('card_screenshot:', outCard)
  console.log('card:\n' + cardText)
  console.log('url:', page.url())
} catch (err) {
  console.error('DRIVE_ERROR', err)
  await page.screenshot({ path: out }).catch(() => {})
  process.exitCode = 1
} finally {
  await browser.close()
}
