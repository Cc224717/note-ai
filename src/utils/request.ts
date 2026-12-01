import axios, {
  type AxiosInstance,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { ElMessage } from 'element-plus'

export interface ApiResponse<T = unknown> {
  code: number
  message: string
  data: T
}

const request: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
})

request.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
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
        ? '后端未启动：请先开 Express(3001) 或 Spring Boot(8080)'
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
      window.location.hash = '#/login'
    }

    return Promise.reject(new Error(msg))
  },
)

export default request
