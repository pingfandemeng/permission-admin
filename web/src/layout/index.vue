<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="aside">
      <div class="logo">
        <el-icon><Lock /></el-icon>
        <span v-if="!collapsed">权限管理系统</span>
      </div>
      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        router
        background-color="#304156"
        text-color="#bfcbd9"
        active-text-color="#409eff"
        class="menu"
      >
        <el-menu-item index="/dashboard">
          <el-icon><HomeFilled /></el-icon>
          <template #title>首页</template>
        </el-menu-item>
        <template v-for="menu in menus" :key="menu.id">
          <el-sub-menu v-if="menu.menuType === 'M'" :index="String(menu.id)">
            <template #title>
              <el-icon v-if="menu.icon"><component :is="menu.icon" /></el-icon>
              <span>{{ menu.menuName }}</span>
            </template>
            <el-menu-item
              v-for="child in visibleChildren(menu)"
              :key="child.id"
              :index="joinPath(menu.path, child.path)"
            >
              <el-icon v-if="child.icon"><component :is="child.icon" /></el-icon>
              <template #title>{{ child.menuName }}</template>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="joinPath('', menu.path)">
            <el-icon v-if="menu.icon"><component :is="menu.icon" /></el-icon>
            <template #title>{{ menu.menuName }}</template>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-icon class="collapse-btn" @click="collapsed = !collapsed">
            <Expand v-if="collapsed" />
            <Fold v-else />
          </el-icon>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/dashboard' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-if="route.meta?.title && route.path !== '/dashboard'">
              {{ route.meta.title }}
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <!-- 通知公告铃铛 -->
          <el-badge :value="unreadCount" :hidden="!unreadCount" :max="99" class="notice-badge">
            <el-icon class="notice-bell" @click="openNoticeDrawer"><Bell /></el-icon>
          </el-badge>
          <el-dropdown @command="onCommand">
            <span class="user-info">
              <el-icon><UserFilled /></el-icon>
              <span>{{ userStore.userInfo.nickname || userStore.userInfo.username }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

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
  </el-container>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import { useUserStore } from '@/store/user'
import { logout } from '@/api/auth'
import { myNotices, unreadNoticeCount, markNoticeRead, markAllNoticesRead } from '@/api/notice'
import { resetDynamicRoutes } from '@/router'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const collapsed = ref(false)

const unreadCount = ref(0)
const drawer = reactive({ visible: false, list: [] })

async function loadUnreadCount() {
  try {
    unreadCount.value = await unreadNoticeCount()
  } catch {
    // 忽略公告接口异常，不影响主流程
  }
}

async function loadMyNotices() {
  try {
    const list = await myNotices()
    drawer.list = list || []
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

const menus = computed(() => userStore.menus || [])

function visibleChildren(menu) {
  return (menu.children || []).filter((c) => c.menuType === 'C' && c.visible !== 1)
}

function joinPath(parent, child) {
  const p = (parent || '').replace(/\/+$/, '')
  const c = (child || '').replace(/^\/+/, '')
  if (!p) return '/' + c
  return p.startsWith('/') ? `${p}/${c}` : `/${p}/${c}`
}

onMounted(() => {
  loadUnreadCount()
})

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
      // 即使后端登出失败也清理本地
    }
    userStore.clearSession()
    resetDynamicRoutes()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}
</script>

<style scoped>
.layout {
  height: 100%;
}
.aside {
  background: #304156;
  transition: width 0.2s;
  overflow-x: hidden;
}
.logo {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  font-weight: 600;
  font-size: 16px;
  white-space: nowrap;
}
.menu {
  border-right: none;
}
.header {
  height: 56px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #ebeef5;
  padding: 0 16px;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}
.collapse-btn {
  font-size: 20px;
  cursor: pointer;
}
.notice-badge {
  margin-right: 18px;
  cursor: pointer;
}
.notice-bell {
  font-size: 20px;
  color: #606266;
}
.notice-bell:hover {
  color: #409eff;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  color: #303133;
}
.drawer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.drawer-tip {
  color: #909399;
  font-size: 13px;
}
.notice-item {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 10px;
  background: #fff;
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
  color: #303133;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.notice-meta {
  color: #909399;
  font-size: 12px;
  margin: 6px 0;
}
.notice-content {
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
.notice-action {
  text-align: right;
  margin-top: 6px;
}
.main {
  padding: 16px;
  background: #f5f7fa;
  overflow: auto;
}
</style>
