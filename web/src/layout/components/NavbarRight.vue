<template>
  <div class="navbar-right">
    <el-tooltip content="全屏" placement="bottom">
      <el-icon class="toolbar-icon" @click="toggleFullscreen">
        <FullScreen />
      </el-icon>
    </el-tooltip>

    <!-- 待办 -->
    <el-badge :value="todoCount" :hidden="!todoCount" :max="99" class="notice-badge">
      <el-icon class="toolbar-icon" @click="goTodo"><Checked /></el-icon>
    </el-badge>

    <!-- 通知公告铃铛 -->
    <el-badge :value="unreadCount" :hidden="!unreadCount" :max="99" class="notice-badge">
      <el-icon class="toolbar-icon" @click="openNoticeDrawer"><Bell /></el-icon>
    </el-badge>

    <Settings />

    <el-dropdown @command="onCommand">
      <span class="user-info">
        <el-avatar :size="26" class="avatar">{{ avatarText }}</el-avatar>
        <span class="user-name">{{ userStore.userInfo.nickname || userStore.userInfo.username || '管理员' }}</span>
        <el-icon><ArrowDown /></el-icon>
      </span>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item command="profile">个人中心</el-dropdown-item>
          <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>

    <!-- 我的通知公告抽屉 -->
    <el-drawer v-model="drawer.visible" title="我的通知与公告" size="460px">
      <div class="drawer-toolbar">
        <span class="drawer-tip">未读 {{ unreadCount }} 条</span>
        <el-button type="primary" link :disabled="!unreadCount" @click="readAll">全部标为已读</el-button>
      </div>
      <el-empty v-if="!drawer.list.length" description="暂无通知公告" />
      <div v-for="item in drawer.list" :key="item.id" class="notice-item" :class="{ unread: !item.read }">
        <div class="notice-head">
          <el-tag size="small" :type="item.noticeType === 1 ? 'success' : 'info'">
            {{ item.noticeType === 1 ? '通知' : '公告' }}
          </el-tag>
          <span class="notice-title">{{ item.title }}</span>
          <el-tag v-if="!item.read" size="small" type="danger" effect="plain">未读</el-tag>
        </div>
        <div class="notice-meta">{{ item.createBy || '-' }} · {{ item.createTime }}</div>
        <div class="notice-content">{{ item.content }}</div>
        <div v-if="!item.read" class="notice-action">
          <el-button type="primary" link size="small" @click="readOne(item)">标为已读</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Bell, Checked, FullScreen } from '@element-plus/icons-vue'
import { wfSummary } from '@/api/workflow'
import { useUserStore } from '@/store/user'
import { logout } from '@/api/auth'
import { resetDynamicRoutes } from '@/router'
import { myNotices, unreadNoticeCount, markNoticeRead, markAllNoticesRead } from '@/api/notice'
import Settings from './Settings.vue'

const router = useRouter()
const userStore = useUserStore()

const unreadCount = ref(0)
const todoCount = ref(0)
const drawer = reactive({ visible: false, list: [] })

const avatarText = computed(() => {
  const name = userStore.userInfo.nickname || userStore.userInfo.username || 'A'
  return name.slice(0, 1).toUpperCase()
})

async function loadUnreadCount() {
  try {
    unreadCount.value = await unreadNoticeCount()
  } catch {
    // 忽略公告接口异常
  }
  try {
    const summary = await wfSummary()
    todoCount.value = summary?.todoCount || 0
  } catch {
    todoCount.value = 0
  }
}

function goTodo() {
  router.push('/workbench/todo')
}

async function loadMyNotices() {
  try {
    drawer.list = (await myNotices()) || []
  } catch {
    drawer.list = []
  }
}

async function openNoticeDrawer() {
  await loadMyNotices()
  drawer.visible = true
}

async function readOne(item) {
  if (item.read) return
  await markNoticeRead(item.id)
  item.read = true
  loadUnreadCount()
}

async function readAll() {
  await markAllNoticesRead()
  drawer.list.forEach((i) => (i.read = true))
  unreadCount.value = 0
  ElMessage.success('已全部标为已读')
}

function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen?.()
  } else {
    document.exitFullscreen?.()
  }
}

async function onCommand(command) {
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  if (command === 'logout') {
    try {
      await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    } catch {
      return
    }
    try {
      await logout()
    } catch {
      // 后端登出失败也清理本地
    }
    userStore.clearSession()
    resetDynamicRoutes()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}

onMounted(() => {
  loadUnreadCount()
})
</script>

<style scoped>
.navbar-right {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  height: var(--theme-header-height);
}
.toolbar-icon {
  height: var(--theme-header-height);
  width: 40px;
  font-size: 18px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--theme-header-text-color);
}
.toolbar-icon:hover {
  background: var(--theme-header-hover-color);
}
.notice-badge {
  display: inline-flex;
}
.notice-badge :deep(.el-badge__content) {
  top: 12px;
  right: 14px;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  padding: 0 8px;
  height: var(--theme-header-height);
  color: var(--theme-header-text-color);
}
.user-info:hover {
  background: var(--theme-header-hover-color);
}
.avatar {
  background: var(--el-color-primary);
  color: #fff;
  font-size: 13px;
}
.user-name {
  font-size: 14px;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.drawer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.drawer-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.notice-item {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 10px;
  background: var(--el-bg-color);
}
.notice-item.unread {
  border-color: #fbc4c4;
  background: #fef6f6;
}
.notice-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.notice-title {
  font-weight: 600;
  color: var(--el-text-color-primary);
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.notice-meta {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin: 6px 0;
}
.notice-content {
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
.notice-action {
  text-align: right;
  margin-top: 6px;
}
</style>
