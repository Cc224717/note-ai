import axios, {
  type AxiosInstance,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { ElMessage } from 'element-plus'
import { shouldUseDemoApi } from '@/utils/demoMode'
import { resolveDemoRequest } from '@/utils/demoApi'

export interface ApiResponse<T = unknown> {
  code: number
  message: string
  data: T
}

/** 生成 16 位十六进制 traceId（兼容非 HTTPS 环境，不依赖 crypto.randomUUID） */
function newTraceId() {
  let s = ''
  for (let i = 0; i < 16; i++) s += Math.floor(Math.random() * 16).toString(16)
  return s
}

const request: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
})

/** 演示站专用 adapter：完全不发网络请求 */
async function demoAdapter(cfg: InternalAxiosRequestConfig) {
  if (cfg.responseType === 'blob') {
    const blob = new Blob(['在线演示模式不支持该导出'], {
      type: 'text/plain;charset=utf-8',
    })
    return {
      data: blob,
      status: 200,
      statusText: 'OK',
      headers: {},
      config: cfg,
      request: {},
    }
  }
  const data = await resolveDemoRequest(cfg)
  return {
    data: data ?? { code: 1, message: '演示接口未实现', data: null },
    status: 200,
    statusText: 'OK',
    headers: { 'content-type': 'application/json' },
    config: cfg,
    request: {},
  }
}

// 静态站启动时就挂上，避免个别请求漏拦截打到 GitHub Pages
if (shouldUseDemoApi()) {
  request.defaults.adapter = demoAdapter
}

request.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    // 链路追踪：后端会把同一个 traceId 写入所有日志，排查问题时可按它串联前后端
    config.headers['X-Trace-Id'] = newTraceId()

    // GitHub Pages / 手动演示模式：不打真实网络，走前端假数据
    if (shouldUseDemoApi()) {
      config.adapter = demoAdapter
    }
    return config
  },
  (error) => Promise.reject(error),
)

request.interceptors.response.use(
  (response: AxiosResponse<ApiResponse>) => {
    const res = response.data
    if (res && typeof res.code === 'number' && res.code !== 0) {
      ElMessage.error(res.message || '请求失败')
      if (res.code === 401) {
        localStorage.removeItem('token')
        localStorage.removeItem('userInfo')
        localStorage.removeItem('userRole')
        window.location.hash = '#/login'
      }
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return response
  },
  (error) => {
    const status = error.response?.status
    const backendMsg = error.response?.data?.message
    const isProxyDown =
      error.code === 'ECONNREFUSED' ||
      /ECONNREFUSED|Network Error|proxy/i.test(String(error.message || ''))
    const msg =
      backendMsg ||
      (isProxyDown
        ? '后端未启动：请先在 IDEA 中启动 Spring Boot 后端（端口 8080）'
        : status === 401
          ? '登录已过期，请重新登录'
          : status === 403
            ? '没有权限访问'
            : status === 404
              ? '资源不存在'
              : status >= 500
                ? '服务器错误（请确认后端已启动且代理端口正确）'
                : error.message || '网络异常')

    ElMessage.error(msg)

    if (status === 401) {
      localStorage.removeItem('token')
      localStorage.removeItem('userInfo')
      localStorage.removeItem('userRole')
      window.location.hash = '#/login'
    }

    return Promise.reject(new Error(msg))
  },
)

export default request
