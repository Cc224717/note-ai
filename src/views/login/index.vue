<template>
  <div class="login-page">
    <div class="login-shell">
      <section class="hero-pane">
        <div class="grid-glow"></div>
        <div class="glass">
          <div class="orb orb-a"></div>
          <div class="orb orb-b"></div>
          <div class="hero-copy">
            <p class="eyebrow">Knowledge · AI · Notes</p>
            <h1>NoteAI</h1>
            <p class="desc">
              极简科技风知识笔记平台。沉淀灵感、AI 总结、图谱连结，一站完成。
            </p>
            <ul class="features">
              <li class="feature-item">Markdown 沉浸式写作</li>
              <li class="feature-item">AI 一键总结与智能检索</li>
              <li class="feature-item">知识节点可视化探索</li>
            </ul>
          </div>
        </div>
      </section>

      <section class="form-pane">
        <div class="form-card">
          <h2>{{ isRegister ? '创建账号' : '欢迎回来' }}</h2>
          <p class="tip">{{ isRegister ? '注册后即可开启智能笔记之旅' : '登录以同步你的知识库' }}</p>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            class="underline-form"
            size="large"
            @keyup.enter="handleSubmit"
          >
            <el-form-item prop="username">
              <el-input
                v-model="form.username"
                placeholder="账号"
                :prefix-icon="User"
                clearable
              />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="form.password"
                type="password"
                placeholder="密码"
                show-password
                :prefix-icon="Lock"
              />
            </el-form-item>
            <el-form-item v-if="isRegister" prop="nickname">
              <el-input v-model="form.nickname" placeholder="昵称（可选）" :prefix-icon="Avatar" />
            </el-form-item>

            <button
              type="button"
              class="gradient-btn"
              :class="{ loading }"
              :disabled="loading"
              @click="handleSubmit"
            >
              <span v-if="loading" class="spinner"></span>
              <span>{{ loading ? '登录中…' : isRegister ? '注册并登录' : '登录' }}</span>
            </button>
          </el-form>

          <div v-if="showOnlineDemo" class="demo-panel">
            <p class="demo-tip">
              当前是 GitHub Pages 在线演示站（无后端）。可直接用演示账号登录，或一键进入：
            </p>
            <div class="demo-actions">
              <button type="button" class="demo-btn" :disabled="loading" @click="enterDemo('alice')">
                学生演示进入
              </button>
              <button
                type="button"
                class="demo-btn ghost"
                :disabled="loading"
                @click="enterDemo('admin')"
              >
                管理员演示进入
              </button>
            </div>
          </div>

          <div class="switch-row">
            <span>{{ isRegister ? '已有账号？' : '还没有账号？' }}</span>
            <el-button link type="primary" @click="toggleMode">
              {{ isRegister ? '去登录' : '去注册' }}
            </el-button>
          </div>
          <p class="hint">演示账号：admin / 123456（管理员），alice / 123456（学生）</p>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { ElMessage } from 'element-plus'
import { Avatar, Lock, User } from '@element-plus/icons-vue'
import { loginApi, registerApi } from '@/api/auth'
import { useUserStore } from '@/store/user'
import { enableDemoMode, isStaticDemoHost, shouldUseDemoApi } from '@/utils/demoMode'
import { DEMO_USERS } from '@/utils/demoData'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const isRegister = ref(false)
const loading = ref(false)
const formRef = ref<FormInstance>()

/** 静态站或已开演示模式时展示一键入口 */
const showOnlineDemo = computed(() => isStaticDemoHost() || shouldUseDemoApi())

const form = reactive({
  username: '',
  password: '',
  nickname: '',
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 3, message: '账号至少 3 位', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少 6 位', trigger: 'blur' },
  ],
}

function toggleMode() {
  isRegister.value = !isRegister.value
}

const STUDENT_PREFIXES = ['/home', '/my-notes', '/graph', '/editor', '/note', '/categories']

function isStudentTarget(path: string) {
  return STUDENT_PREFIXES.some((p) => path === p || path.startsWith(`${p}/`))
}

function isAdminTarget(path: string) {
  return path === '/admin' || path.startsWith('/admin/')
}

function resolvePostLoginPath(role: string) {
  const fallback = role === 'admin' ? '/admin/dashboard' : '/home'
  const raw = String(route.query.redirect || '').trim()
  if (!raw.startsWith('/') || raw.startsWith('//') || raw.startsWith('/login')) {
    return fallback
  }
  // 管理员不能跟 redirect=/home 进学生页（否则守卫来回跳，演示站还容易卡在登录页）
  if (role === 'admin' && !isAdminTarget(raw)) return fallback
  if (role === 'student' && isAdminTarget(raw)) return fallback
  if (role === 'admin' && isStudentTarget(raw)) return fallback
  return raw
}

function buildHashUrl(path: string) {
  const base = import.meta.env.BASE_URL || '/'
  const normalized = base.endsWith('/') ? base : `${base}/`
  const target = path.startsWith('/') ? path : `/${path}`
  return `${normalized}#${target}`
}

async function goAfterLogin(role: string, options?: { forceHome?: boolean }) {
  const target = options?.forceHome
    ? role === 'admin'
      ? '/admin/dashboard'
      : '/home'
    : resolvePostLoginPath(role)

  // 静态站用整页跳转：避开 login→redirect 导航卡死，也顺带刷新到最新前端资源
  if (isStaticDemoHost() || shouldUseDemoApi()) {
    window.location.assign(buildHashUrl(target))
    return
  }

  try {
    await router.replace(target)
  } catch {
    window.location.assign(buildHashUrl(target))
  }
}

async function enterDemo(account: 'alice' | 'admin') {
  loading.value = true
  try {
    enableDemoMode()
    const info = DEMO_USERS[account].userInfo
    userStore.setAuth(`demo-token-${info.id}`, { ...info })
    ElMessage.success(account === 'admin' ? '已进入管理员演示' : '已进入学生演示')
    // 演示按钮固定进各自首页，忽略 URL 上的 redirect=/home
    await goAfterLogin(info.role, { forceHome: true })
  } finally {
    loading.value = false
  }
}

async function handleSubmit() {
  if (!formRef.value) return
  await formRef.value.validate()
  loading.value = true
  try {
    // 静态站：本地校验演示账号，完全不发网络请求，避免 405 / 跳转失败
    if (isStaticDemoHost() || shouldUseDemoApi()) {
      enableDemoMode()
      if (isRegister.value) {
        throw new Error('在线演示站不支持注册，请使用 alice / admin（密码 123456）')
      }
      const account = DEMO_USERS[form.username.trim()]
      if (!account || account.password !== form.password) {
        throw new Error('账号或密码错误（演示账号：admin / alice，密码 123456）')
      }
      userStore.setAuth(`demo-token-${account.userInfo.id}`, { ...account.userInfo })
      ElMessage.success('演示登录成功')
      await goAfterLogin(account.userInfo.role)
      return
    }

    const res = isRegister.value
      ? await registerApi({
          username: form.username,
          password: form.password,
          nickname: form.nickname,
        })
      : await loginApi({ username: form.username, password: form.password })

    userStore.setAuth(res.data.token, res.data.userInfo)
    ElMessage.success(isRegister.value ? '注册成功' : '登录成功')
    await goAfterLogin(res.data.userInfo.role)
  } catch (e) {
    ElMessage.error((e as Error).message || '操作失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.login-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(145deg, #eef3f9 0%, #f5f7fa 50%, #e8eef8 100%);
}

.login-shell {
  width: min(1080px, 100%);
  min-height: 580px;
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  border-radius: 20px;
  overflow: hidden;
  box-shadow: 0 24px 64px rgba(15, 23, 42, 0.16);
  background: #fff;
  opacity: 0;
  transform: translateY(16px);
  animation: shell-enter 0.7s cubic-bezier(0.22, 1, 0.36, 1) 0.05s forwards;
}

.hero-pane {
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(ellipse at 20% 20%, rgba(22, 119, 255, 0.35), transparent 45%),
    radial-gradient(ellipse at 80% 70%, rgba(124, 58, 237, 0.28), transparent 50%),
    linear-gradient(160deg, #0b1224 0%, #0f172a 45%, #13233f 100%);
}

.grid-glow {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
  background-size: 36px 36px;
  mask-image: radial-gradient(circle at 40% 40%, #000 20%, transparent 75%);
  animation: grid-drift 18s linear infinite;
}

.glass {
  position: absolute;
  inset: 28px;
  border-radius: 18px;
  backdrop-filter: blur(20px) saturate(1.2);
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.22);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.15);
  overflow: hidden;
  padding: 40px 36px;
  color: #fff;
}

.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(2px);
  opacity: 0.5;
  will-change: transform;
}

.orb-a {
  width: 180px;
  height: 180px;
  background: #1677ff;
  top: -50px;
  right: -30px;
  animation: float-pulse 9s ease-in-out infinite;
}

.orb-b {
  width: 120px;
  height: 120px;
  background: #7c3aed;
  bottom: 50px;
  left: 24px;
  animation: float-pulse 10s ease-in-out infinite reverse;
  animation-delay: -3s;
}

.hero-copy {
  position: relative;
  z-index: 1;
  max-width: 360px;
}

.eyebrow {
  letter-spacing: 0.14em;
  text-transform: uppercase;
  font-size: 12px;
  opacity: 0.75;
  margin-bottom: 12px;
}

h1 {
  font-size: 46px;
  font-weight: 800;
  letter-spacing: 0.02em;
  margin-bottom: 16px;
}

.desc {
  font-size: 15px;
  line-height: 1.7;
  opacity: 0.9;
  margin-bottom: 28px;
}

.features {
  display: grid;
  gap: 10px;

  .feature-item {
    padding: 10px 14px;
    border-radius: 10px;
    background: rgba(255, 255, 255, 0.1);
    border: 1px solid rgba(255, 255, 255, 0.16);
    font-size: 14px;
    opacity: 0;
    transform: translateY(12px);
    animation: feature-enter 0.55s cubic-bezier(0.22, 1, 0.36, 1) forwards;
    transition:
      background var(--transition),
      padding-left var(--transition);

    &:nth-child(1) {
      animation-delay: 0.35s;
    }

    &:nth-child(2) {
      animation-delay: 0.48s;
    }

    &:nth-child(3) {
      animation-delay: 0.61s;
    }

    &:hover {
      background: rgba(255, 255, 255, 0.16);
      padding-left: 18px;
    }
  }
}

.form-pane {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 32px;
  background: #fff;
}

.form-card {
  width: min(360px, 100%);

  h2 {
    font-size: 28px;
    margin-bottom: 8px;
    color: var(--color-text-primary);
  }

  .tip {
    color: var(--color-text-secondary);
    margin-bottom: 28px;
    font-size: 14px;
  }
}

.underline-form {
  :deep(.el-form-item) {
    margin-bottom: 22px;
  }

  :deep(.el-input__wrapper) {
    position: relative;
    box-shadow: none !important;
    border-radius: 0;
    background: transparent;
    border-bottom: 1.5px solid #e5e6eb;
    padding-left: 0;
    transition:
      border-color 0.3s ease,
      border-bottom-width 0.3s ease,
      box-shadow 0.35s ease !important;
  }

  :deep(.el-input__wrapper:hover) {
    border-bottom-color: rgba(22, 119, 255, 0.45);
  }

  :deep(.el-input__wrapper.is-focus) {
    border-bottom-color: var(--color-primary);
    border-bottom-width: 2.5px;
    box-shadow: 0 6px 14px -8px rgba(22, 119, 255, 0.55) !important;
  }

  :deep(.el-input__inner) {
    height: 42px;
  }
}

.gradient-btn {
  position: relative;
  width: 100%;
  height: 46px;
  margin-top: 8px;
  border: none;
  border-radius: 12px;
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  overflow: hidden;
  isolation: isolate;
  background: linear-gradient(120deg, #1677ff 0%, #3b82f6 35%, #6d28d9 70%, #1677ff 100%);
  background-size: 220% 220%;
  background-position: 0% 50%;
  box-shadow: 0 8px 20px rgba(22, 119, 255, 0.28);
  transition:
    transform 0.2s ease,
    box-shadow 0.3s ease,
    background-position 1.2s ease;

  &::after {
    content: '';
    position: absolute;
    inset: 0;
    z-index: 0;
    background: linear-gradient(
      105deg,
      transparent 35%,
      rgba(255, 255, 255, 0.28) 48%,
      rgba(255, 255, 255, 0.4) 52%,
      transparent 65%
    );
    transform: translateX(-120%);
    pointer-events: none;
  }

  > span {
    position: relative;
    z-index: 1;
  }

  &:hover:not(:disabled) {
    transform: translateY(-2px);
    background-position: 100% 50%;
    box-shadow: 0 12px 28px rgba(109, 40, 217, 0.3);

    &::after {
      animation: btn-shine 0.85s ease;
    }
  }

  &:active:not(:disabled) {
    transform: scale(0.98);
    box-shadow: 0 4px 12px rgba(22, 119, 255, 0.22);
  }

  &:disabled {
    cursor: wait;
    opacity: 0.85;
  }

  &.loading {
    animation: btn-pulse 1.2s ease-in-out infinite;
  }
}

.spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255, 255, 255, 0.35);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.7s linear infinite;
}

.demo-panel {
  margin-top: 16px;
  padding: 12px 14px;
  border-radius: 12px;
  background: rgba(22, 119, 255, 0.06);
  border: 1px solid rgba(22, 119, 255, 0.14);
}

.demo-tip {
  margin: 0;
  font-size: 12px;
  line-height: 1.55;
  color: var(--color-text-secondary);
}

.demo-actions {
  margin-top: 10px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.demo-btn {
  height: 36px;
  border: none;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  color: #fff;
  background: #1677ff;
  transition: opacity 0.2s ease, transform 0.2s ease;

  &:hover:not(:disabled) {
    transform: translateY(-1px);
    opacity: 0.92;
  }

  &:disabled {
    opacity: 0.7;
    cursor: wait;
  }

  &.ghost {
    color: #1677ff;
    background: #fff;
    border: 1px solid rgba(22, 119, 255, 0.35);
  }
}

.switch-row {
  margin-top: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  color: var(--color-text-secondary);
  font-size: 14px;
}

.hint {
  margin-top: 12px;
  text-align: center;
  font-size: 12px;
  color: var(--color-text-secondary);
}

@keyframes shell-enter {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@keyframes float-pulse {
  0%,
  100% {
    transform: translateY(0) scale(1);
  }
  50% {
    transform: translateY(-16px) scale(1.08);
  }
}

@keyframes feature-enter {
  from {
    opacity: 0;
    transform: translateY(12px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@keyframes btn-shine {
  from {
    transform: translateX(-120%);
  }
  to {
    transform: translateX(120%);
  }
}

@keyframes grid-drift {
  from {
    transform: translate(0, 0);
  }
  to {
    transform: translate(36px, 36px);
  }
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes btn-pulse {
  0%,
  100% {
    box-shadow: 0 8px 20px rgba(22, 119, 255, 0.28);
  }
  50% {
    box-shadow: 0 8px 28px rgba(109, 40, 217, 0.45);
  }
}

@media (max-width: 860px) {
  .login-shell {
    grid-template-columns: 1fr;
  }

  .hero-pane {
    min-height: 240px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .login-shell,
  .grid-glow,
  .orb-a,
  .orb-b,
  .feature-item,
  .gradient-btn.loading,
  .spinner {
    animation: none !important;
  }

  .login-shell,
  .feature-item {
    opacity: 1;
    transform: none;
  }

  .gradient-btn {
    transition: none;

    &::after {
      display: none;
    }

    &:hover:not(:disabled),
    &:active:not(:disabled) {
      transform: none;
    }
  }

  .underline-form {
    :deep(.el-input__wrapper) {
      transition: border-color 0.15s ease !important;
    }

    :deep(.el-input__wrapper.is-focus) {
      box-shadow: none !important;
    }
  }

  .features .feature-item:hover {
    padding-left: 14px;
  }
}
</style>
