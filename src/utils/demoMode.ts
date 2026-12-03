const DEMO_KEY = 'noteai_demo'

/** 是否部署在 GitHub Pages 等纯静态站（无后端） */
export function isStaticDemoHost() {
  if (typeof location === 'undefined') return false
  const host = location.hostname || ''
  // github.io / 本地预览 file 协议都走演示
  return /github\.io/i.test(host) || location.protocol === 'file:'
}

/**
 * 是否走前端演示 API：
 * - 已配置 VITE_API_BASE_URL 时优先连真后端
 * - 静态站默认开启；本地也可手动开启
 */
export function shouldUseDemoApi() {
  if (import.meta.env.VITE_API_BASE_URL) return false
  if (typeof localStorage !== 'undefined' && localStorage.getItem(DEMO_KEY) === '1') return true
  return isStaticDemoHost()
}

export function enableDemoMode() {
  localStorage.setItem(DEMO_KEY, '1')
}

export function disableDemoMode() {
  localStorage.removeItem(DEMO_KEY)
}

export function isDemoModeEnabled() {
  return typeof localStorage !== 'undefined' && localStorage.getItem(DEMO_KEY) === '1'
}
