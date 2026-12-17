<template>
  <el-container class="layout-container" :class="['layout-' + theme.layout]">
    <!-- 纵向布局：左侧整列菜单 -->
    <template v-if="theme.layout === 'vertical'">
      <el-aside class="layout-sidebar layout-sidebar-aside" :class="sidebarClass">
        <Logo v-if="theme.isLogo" />
        <SidebarMenu :menus="menus" />
      </el-aside>
      <el-container class="layout-body">
        <el-header class="layout-header" :style="headerHeight">
          <div class="navbar-container" :class="headerClass">
            <NavbarLeft :menus="menus" />
            <NavbarRight />
          </div>
          <Tabs v-if="theme.isTabsView" />
        </el-header>
        <MainView />
      </el-container>
    </template>

    <!-- 分栏布局：左侧一级菜单，右侧子菜单 -->
    <template v-else-if="theme.layout === 'columns'">
      <el-aside class="layout-sidebar layout-sidebar-columns aside-expend" :class="sidebarClass">
        <el-scrollbar>
          <div class="columns-menu">
            <el-menu
              :default-active="activeRootPath"
              background-color="transparent"
              :collapse="false"
              :collapse-transition="false"
              mode="vertical"
            >
              <el-menu-item
                v-for="item in firstLevelMenus"
                :key="item.key"
                :index="item.path"
                @click="handleFirstLevel(item)"
              >
                <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
                <template #title>{{ item.title }}</template>
              </el-menu-item>
            </el-menu>
          </div>
        </el-scrollbar>
      </el-aside>
      <el-container class="layout-body">
        <el-header class="layout-header" :style="headerHeight">
          <div class="navbar-container" :class="headerClass">
            <NavbarLeft :menus="menus" />
            <NavbarRight />
          </div>
        </el-header>
        <div class="layout-columns-main">
          <div v-if="subMenus.length" class="columns-sub-menu">
            <el-menu
              :default-active="route.path"
              :unique-opened="theme.uniqueOpened"
              background-color="transparent"
              :collapse-transition="false"
              mode="vertical"
            >
              <el-menu-item
                v-for="sub in subMenus"
                :key="sub.id"
                :index="sub.path"
                @click="router.push(sub.path)"
              >
                <el-icon v-if="sub.icon"><component :is="sub.icon" /></el-icon>
                <template #title>{{ sub.menuName }}</template>
              </el-menu-item>
            </el-menu>
          </div>
          <div class="layout-columns-content">
            <Tabs v-if="theme.isTabsView" />
            <MainView />
          </div>
        </div>
      </el-container>
    </template>

    <!-- 横向布局：顶部一级菜单 -->
    <template v-else>
      <el-header class="layout-header layout-header-transverse" :style="headerHeight">
        <div class="navbar-container" :class="headerClass">
          <div class="transverse-left">
            <Logo v-if="theme.isLogo" class="logo-transverse" />
            <el-menu
              :default-active="activeRootPath"
              background-color="transparent"
              :collapse="false"
              :collapse-transition="false"
              mode="horizontal"
              :ellipsis="false"
              class="transverse-menu"
            >
              <template v-for="item in firstLevelMenus" :key="item.key">
                <el-sub-menu v-if="item.children?.length" :index="item.path">
                  <template #title>
                    <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
                    <span>{{ item.title }}</span>
                  </template>
                  <el-menu-item
                    v-for="sub in item.children"
                    :key="sub.id"
                    :index="sub.path"
                    @click="router.push(sub.path)"
                  >
                    <el-icon v-if="sub.icon"><component :is="sub.icon" /></el-icon>
                    <template #title>{{ sub.menuName }}</template>
                  </el-menu-item>
                </el-sub-menu>
                <el-menu-item v-else :index="item.path" @click="handleFirstLevel(item)">
                  <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
                  <span>{{ item.title }}</span>
                </el-menu-item>
              </template>
            </el-menu>
          </div>
          <NavbarRight />
        </div>
        <Tabs v-if="theme.isTabsView" />
      </el-header>
      <div class="transverse-content">
        <MainView />
      </div>
    </template>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { HomeFilled } from '@element-plus/icons-vue'
import { useAppStore } from '@/store/app'
import { useUserStore } from '@/store/user'
import Logo from './Logo.vue'
import SidebarMenu from './SidebarMenu.vue'
import NavbarLeft from './NavbarLeft.vue'
import NavbarRight from './NavbarRight.vue'
import Tabs from './Tabs.vue'
import MainView from './MainView.vue'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const userStore = useUserStore()

const theme = computed(() => appStore.theme)
const menus = computed(() => userStore.menus || [])

const sidebarClass = computed(() => {
  const opened = appStore.sidebarOpened ? 'aside-expend' : 'aside-compress'
  const dark = theme.value.sidebarStyle === 'dark' ? 'sidebar-dark' : ''
  return `${opened} ${dark}`
})

const headerClass = computed(() => (theme.value.headerStyle === 'theme' ? 'header-theme' : ''))

const headerHeight = computed(() => {
  if (theme.value.isTabsView && theme.value.layout !== 'columns') return {}
  return { height: 'var(--theme-header-height)' }
})

// 一级菜单（首页 + 目录 + 顶层页面）
const firstLevelMenus = computed(() => {
  const list = [{ key: 'dashboard', title: '首页', icon: 'HomeFilled', path: '/dashboard', children: [] }]
  menus.value.forEach((m) => {
    if (m.menuType === 'M') {
      const children = (m.children || []).filter((c) => c.menuType === 'C' && c.visible !== 1)
      if (children.length) {
        list.push({
          key: String(m.id),
          title: m.menuName,
          icon: m.icon,
          path: joinPath('', m.path),
          children: children.map((c) => ({ ...c, path: joinPath(m.path, c.path) }))
        })
      }
    } else if (m.menuType === 'C' && m.visible !== 1) {
      list.push({ key: String(m.id), title: m.menuName, icon: m.icon, path: joinPath('', m.path), children: [] })
    }
  })
  return list
})

const activeRootPath = computed(() => {
  // 选中当前路由所属一级菜单；无匹配时默认首页
  const found = firstLevelMenus.value.find(
    (item) => item.path === route.path || item.children.some((c) => c.path === route.path)
  )
  return found ? found.path : '/dashboard'
})

const subMenus = computed(() => {
  // 当前路径所在的一级菜单（含独立页面）的子菜单
  const found = firstLevelMenus.value.find(
    (i) => i.path === route.path || i.children.some((c) => c.path === route.path)
  )
  return found ? found.children : []
})

function handleFirstLevel(item) {
  if (item.children?.length) {
    router.push(item.children[0].path)
  } else {
    router.push(item.path)
  }
}

function joinPath(parent, child) {
  const p = (parent || '').replace(/\/+$/, '')
  const c = (child || '').replace(/^\/+/, '')
  if (!p) return '/' + c
  return p.startsWith('/') ? `${p}/${c}` : `/${p}/${c}`
}
</script>

<style scoped>
.layout-sidebar {
  display: flex;
  flex-direction: column;
}
.layout-sidebar-aside {
  flex-shrink: 0;
}
.layout-sidebar-columns {
  width: 80px !important;
  flex-shrink: 0;
}
.layout-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  height: 100%;
}
.layout-header {
  padding: 0 !important;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: calc(40px + var(--theme-header-height));
  flex-shrink: 0;
}
.layout-header-transverse {
  height: calc(40px + var(--theme-header-height));
}
.layout-transverse {
  flex-direction: column !important;
}
.navbar-container {
  height: var(--theme-header-height);
  display: flex;
  align-items: center;
  background: var(--theme-header-bg-color);
  border-bottom: 1px solid var(--theme-border-color-light);
  color: var(--theme-header-text-color);
  padding: 0 8px;
}
.layout-columns-main {
  flex: 1;
  display: flex;
  min-height: 0;
  background: var(--theme-main-bg-color);
}
.columns-sub-menu {
  width: 180px;
  flex-shrink: 0;
  background: var(--theme-menu-bg-color);
  border-right: 1px solid var(--theme-border-color-light);
  overflow-y: auto;
}
.columns-menu {
  padding-top: 4px;
}
.columns-menu :deep(.el-menu-item) {
  height: 56px !important;
  line-height: 56px !important;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
  padding: 0 !important;
  margin: 4px 6px;
  border-radius: 4px;
  font-size: 12px;
}
.columns-menu :deep(.el-menu-item .el-icon) {
  margin: 0 0 4px 0;
  font-size: 18px !important;
}
.columns-menu :deep(.el-menu-item.is-active) {
  border-right: none;
  right: 0;
}
.layout-columns-content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.transverse-left {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  height: 100%;
}
.transverse-content {
  flex: 1;
  width: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--theme-main-bg-color);
}
.logo-transverse {
  width: 200px !important;
  border-bottom: none !important;
}
.transverse-menu {
  border-bottom: none !important;
  height: var(--theme-header-height);
  flex: 1;
  min-width: 0;
}
.transverse-menu :deep(.el-menu-item) {
  height: var(--theme-header-height) !important;
  line-height: var(--theme-header-height) !important;
  border-bottom: none !important;
}
.transverse-menu :deep(.el-menu-item.is-active) {
  border-right: none !important;
  right: 0 !important;
  background-color: unset !important;
  border-bottom: 2px solid var(--el-color-primary) !important;
  color: var(--el-color-primary) !important;
}
</style>
