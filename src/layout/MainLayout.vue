<template>
  <el-container class="main-layout">
    <el-header class="layout-header" height="60px">
      <div class="logo" @click="goHome">
        <div class="logo-mark">N</div>
        <div class="logo-text">
          <span class="brand">NoteAI</span>
          <span class="sub">智能知识笔记</span>
        </div>
      </div>

      <div class="header-actions">
        <span v-if="demoOnline" class="demo-chip" title="GitHub Pages 静态演示，数据为前端假数据">
          在线演示
        </span>
        <button
          v-if="userStore.role === 'student'"
          class="write-btn"
          type="button"
          @click="router.push('/editor')"
        >
          <el-icon><EditPen /></el-icon>
          写笔记
        </button>

        <el-dropdown trigger="click" @command="handleCommand">
          <div class="user-entry">
            <el-avatar :size="36" :src="userStore.avatar" />
            <span class="nickname">{{ userStore.nickname }}</span>
            <el-icon><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人资料</el-dropdown-item>
              <el-dropdown-item v-if="userStore.role === 'student'" command="my">
                我的笔记
              </el-dropdown-item>
              <el-dropdown-item v-if="userStore.role === 'student'" command="editor">
                写笔记
              </el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </el-header>

    <el-container class="body">
      <el-aside width="228px" class="layout-aside">
        <div class="role-badge">
          {{ userStore.role === 'admin' ? 'ADMIN' : 'STUDENT' }}
        </div>
        <el-menu
          :key="userStore.role"
          :default-active="activeMenu"
          router
          class="side-menu"
          background-color="transparent"
          text-color="rgba(255,255,255,0.72)"
          active-text-color="#ffffff"
        >
          <el-menu-item v-for="item in currentMenus" :key="item.path" :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.title }}</span>
          </el-menu-item>
        </el-menu>
      </el-aside>

      <el-main class="layout-main">
        <router-view />
      </el-main>
    </el-container>

    <AiAgent v-if="userStore.role === 'student'" />

    <el-dialog
      v-model="profileVisible"
      title="个人资料"
      width="480px"
      destroy-on-close
      @closed="resetProfileForm"
    >
      <div class="profile-form">
        <div class="avatar-preview">
          <el-avatar :size="72" :src="profileForm.avatar" />
          <div class="preview-meta">
            <div class="preview-name">{{ profileForm.nickname || '未命名' }}</div>
            <div class="preview-role">
              {{ userStore.role === 'admin' ? '管理员' : '学生' }}
            </div>
          </div>
        </div>

        <el-form label-position="top">
          <el-form-item label="昵称" required>
            <el-input
              v-model="profileForm.nickname"
              maxlength="32"
              show-word-limit
              placeholder="输入你喜欢的昵称"
            />
          </el-form-item>

          <el-form-item label="选择头像">
            <div class="avatar-grid">
              <button
                v-for="item in avatarPresets"
                :key="item"
                type="button"
                class="avatar-option"
                :class="{ active: profileForm.avatar === item }"
                @click="profileForm.avatar = item"
              >
                <el-avatar :size="48" :src="item" />
              </button>
            </div>
            <div class="avatar-actions">
              <el-button size="small" @click="randomAvatar">换一批</el-button>
              <el-input
                v-model="customAvatar"
                size="small"
                placeholder="或粘贴自定义头像 URL"
                clearable
                @change="applyCustomAvatar"
              />
            </div>
          </el-form-item>
        </el-form>
      </div>

      <template #footer>
        <el-button @click="profileVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingProfile" @click="saveProfile">
          保存
        </el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
import { computed, reactive, ref, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowDown,
  Collection,
  DataAnalysis,
  Document,
  DocumentChecked,
  EditPen,
  Grid,
  Notebook,
  Share,
  User,
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { logoutApi, updateProfileApi } from '@/api/auth'
import { shouldUseDemoApi } from '@/utils/demoMode'
import { useUserStore } from '@/store/user'
import AiAgent from '@/components/AiAgent.vue'

interface MenuItem {
  path: string
  title: string
  icon: Component
}

/** 学生菜单 */
const studentMenus: MenuItem[] = [
  { path: '/home', title: '笔记广场', icon: Grid },
  { path: '/my-notes', title: '我的笔记', icon: Notebook },
  { path: '/categories', title: '笔记分类', icon: Collection },
  { path: '/graph', title: '知识图谱', icon: Share },
]

/** 管理员菜单 */
const adminMenus: MenuItem[] = [
  { path: '/admin/users', title: '用户管理', icon: User },
  { path: '/admin/review', title: '内容审核', icon: DocumentChecked },
  { path: '/admin/logs', title: '日志中心', icon: Document },
  { path: '/admin/dashboard', title: '数据看板', icon: DataAnalysis },
]

const AVATAR_SEEDS = [
  'Alice',
  'Bob',
  'Cindy',
  'David',
  'Eva',
  'Frank',
  'Grace',
  'Henry',
  'Ivy',
  'Jack',
  'Kate',
  'Leo',
]

function buildAvatar(seed: string) {
  return `https://api.dicebear.com/7.x/avataaars/svg?seed=${encodeURIComponent(seed)}`
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const demoOnline = computed(() => shouldUseDemoApi())

const profileVisible = ref(false)
const savingProfile = ref(false)
const customAvatar = ref('')
const avatarPresets = ref<string[]>(AVATAR_SEEDS.slice(0, 8).map(buildAvatar))
const profileForm = reactive({
  nickname: '',
  avatar: '',
})

/** 根据角色动态返回菜单 */
const currentMenus = computed<MenuItem[]>(() =>
  userStore.role === 'admin' ? adminMenus : studentMenus,
)

const activeMenu = computed(() => {
  if (userStore.role === 'admin') {
    if (route.path.startsWith('/admin')) return route.path
    return '/admin/dashboard'
  }
  if (route.path.startsWith('/note')) return '/home'
  if (route.path.startsWith('/editor')) return '/my-notes'
  return route.path
})

function goHome() {
  router.push(userStore.role === 'admin' ? '/admin/dashboard' : '/home')
}

function openProfile() {
  profileForm.nickname = userStore.nickname
  profileForm.avatar = userStore.avatar
  customAvatar.value = ''
  ensureCurrentInPresets()
  profileVisible.value = true
}

function ensureCurrentInPresets() {
  if (profileForm.avatar && !avatarPresets.value.includes(profileForm.avatar)) {
    avatarPresets.value = [profileForm.avatar, ...avatarPresets.value.slice(0, 7)]
  }
}

function randomAvatar() {
  const shuffled = [...AVATAR_SEEDS].sort(() => Math.random() - 0.5)
  const next = shuffled.slice(0, 8).map(buildAvatar)
  if (profileForm.avatar && !next.includes(profileForm.avatar)) {
    next[0] = profileForm.avatar
  }
  avatarPresets.value = next
}

function applyCustomAvatar() {
  const url = customAvatar.value.trim()
  if (!url) return
  profileForm.avatar = url
  ensureCurrentInPresets()
}

function resetProfileForm() {
  customAvatar.value = ''
}

async function saveProfile() {
  const nickname = profileForm.nickname.trim()
  const avatar = profileForm.avatar.trim()
  if (!nickname) {
    ElMessage.warning('请填写昵称')
    return
  }
  if (!avatar) {
    ElMessage.warning('请选择头像')
    return
  }

  savingProfile.value = true
  try {
    const res = await updateProfileApi({ nickname, avatar })
    const info = res.data
    userStore.updateProfile({
      nickname: info.nickname,
      avatar: info.avatar,
    })
    ElMessage.success('个人资料已更新')
    profileVisible.value = false
  } catch {
    /* request 拦截器已提示 */
  } finally {
    savingProfile.value = false
  }
}

async function handleCommand(cmd: string) {
  if (cmd === 'profile') openProfile()
  if (cmd === 'my') router.push('/my-notes')
  if (cmd === 'editor') router.push('/editor')
  if (cmd === 'logout') {
    await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    // 通知后端留下登出审计记录；失败不影响本地退出
    await logoutApi().catch(() => undefined)
    userStore.logout()
    router.push('/login')
  }
}
</script>

<style scoped lang="scss">
.main-layout {
  height: 100%;
  background: $bg-page;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  z-index: 10;
}

.logo {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;

  .logo-mark {
    width: 36px;
    height: 36px;
    border-radius: 10px;
    background: linear-gradient(135deg, #69b1ff, #0958d9);
    color: #fff;
    font-weight: 700;
    font-size: 18px;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .logo-text {
    display: flex;
    flex-direction: column;
    line-height: 1.2;
  }

  .brand {
    font-size: 18px;
    font-weight: 700;
    color: $text-primary;
  }

  .sub {
    font-size: 12px;
    color: $text-secondary;
  }
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.demo-chip {
  display: inline-flex;
  align-items: center;
  height: 28px;
  padding: 0 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: #0958d9;
  background: rgba(22, 119, 255, 0.1);
  border: 1px solid rgba(22, 119, 255, 0.2);
}

.write-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 16px;
  border: none;
  border-radius: 10px;
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  background: linear-gradient(120deg, #69b1ff 0%, #1677ff 45%, #0958d9 100%);
  box-shadow: 0 4px 12px rgba(22, 119, 255, 0.25);
  transition:
    transform 0.25s ease,
    box-shadow 0.25s ease;

  &:hover {
    transform: translateY(-2px) scale(1.03);
    box-shadow: 0 10px 24px rgba(22, 119, 255, 0.38);
  }
}

.user-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 20px;
  transition: background var(--transition);

  &:hover {
    background: #f0f2f5;
  }

  .nickname {
    font-size: 14px;
    color: $text-regular;
  }
}

.body {
  height: calc(100% - 60px);
}

.layout-aside {
  position: relative;
  overflow: hidden;
  background: rgba(26, 27, 38, 0.92);
  backdrop-filter: blur(10px);
  -webkit-backdrop-filter: blur(10px);
  border-right: 1px solid rgba(255, 255, 255, 0.06);

  &::before {
    content: '';
    position: absolute;
    inset: 0;
    background:
      radial-gradient(circle at 20% 10%, rgba(22, 119, 255, 0.18), transparent 40%),
      linear-gradient(180deg, #1a1b26 0%, #151621 100%);
    z-index: 0;
  }
}

.role-badge {
  position: relative;
  z-index: 1;
  margin: 16px 18px 4px;
  display: inline-flex;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  letter-spacing: 0.08em;
  color: rgba(255, 255, 255, 0.75);
  background: rgba(22, 119, 255, 0.18);
  border: 1px solid rgba(22, 119, 255, 0.35);
}

.side-menu {
  position: relative;
  z-index: 1;
  border-right: none;
  height: calc(100% - 48px);
  padding: 10px 0 18px;
  background: transparent !important;

  :deep(.el-menu-item) {
    position: relative;
    margin: 10px 14px;
    border-radius: 12px;
    height: 46px;
    line-height: 46px;
    overflow: hidden;
    transition:
      background 0.25s ease,
      color 0.25s ease,
      transform 0.25s ease;

    &::before {
      content: '';
      position: absolute;
      left: 0;
      top: 10px;
      bottom: 10px;
      width: 3px;
      border-radius: 0 3px 3px 0;
      background: transparent;
      box-shadow: none;
      transition: all 0.25s ease;
    }

    &:hover {
      background: rgba(255, 255, 255, 0.06) !important;
    }

    &.is-active {
      background: rgba(22, 119, 255, 0.18) !important;
      color: #fff !important;

      &::before {
        background: #1677ff;
        box-shadow: 0 0 10px rgba(22, 119, 255, 0.85);
      }
    }
  }
}

.layout-main {
  padding: 0;
  overflow: auto;
  background: #f7f9fc;
}

.profile-form {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.avatar-preview {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  margin-bottom: 8px;
  border-radius: 12px;
  background: #f5f8ff;
  border: 1px solid #e6eeff;
}

.preview-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.preview-name {
  font-size: 16px;
  font-weight: 600;
  color: $text-primary;
}

.preview-role {
  font-size: 12px;
  color: $text-secondary;
}

.avatar-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  width: 100%;
}

.avatar-option {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 8px;
  border: 2px solid transparent;
  border-radius: 14px;
  background: #f7f9fc;
  cursor: pointer;
  transition:
    border-color 0.2s ease,
    transform 0.2s ease,
    background 0.2s ease;

  &:hover {
    transform: translateY(-1px);
    background: #eef5ff;
  }

  &.active {
    border-color: #1677ff;
    background: #e6f4ff;
  }
}

.avatar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  width: 100%;
}
</style>
