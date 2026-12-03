import request, { type ApiResponse } from '@/utils/request'

export type UserRole = 'student' | 'admin'

export interface LoginForm {
  username: string
  password: string
}

export interface RegisterForm {
  username: string
  password: string
  nickname?: string
}

export interface UserInfo {
  id: string
  username: string
  nickname: string
  avatar: string
  role: UserRole
}

export interface AuthResult {
  token: string
  userInfo: UserInfo
}

/** 登录 */
export async function loginApi(data: LoginForm) {
  const res = await request.post<any, { data: ApiResponse<AuthResult> }>('/auth/login', data)
  return res.data
}

/** 注册 */
export async function registerApi(data: RegisterForm) {
  const res = await request.post<any, { data: ApiResponse<AuthResult> }>('/auth/register', data)
  return res.data
}

/** 退出登录（令牌无状态，后端仅记录登出审计日志） */
export async function logoutApi() {
  const res = await request.post<any, { data: ApiResponse<boolean> }>('/auth/logout')
  return res.data
}

export interface ProfileForm {
  nickname: string
  avatar: string
}

/** 更新个人资料（昵称 / 头像） */
export async function updateProfileApi(data: ProfileForm) {
  const res = await request.put<any, { data: ApiResponse<UserInfo> }>('/auth/profile', data)
  return res.data
}
