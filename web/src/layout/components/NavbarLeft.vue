<template>
  <div class="navbar-left">
    <Hamburger />
    <el-tooltip content="刷新当前页" placement="bottom">
      <el-icon class="toolbar-icon" @click="refresh"><Refresh /></el-icon>
    </el-tooltip>
    <el-breadcrumb v-if="theme.isBreadcrumb" separator="/" class="breadcrumb">
      <el-breadcrumb-item :to="{ path: '/dashboard' }">首页</el-breadcrumb-item>
      <template v-for="item in breadcrumbs" :key="item.path">
        <el-breadcrumb-item v-if="item.path">{{ item.title }}</el-breadcrumb-item>
      </template>
    </el-breadcrumb>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { useAppStore } from '@/store/app'
import Hamburger from './Hamburger.vue'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const theme = computed(() => appStore.theme)

// 面包屑：一级菜单名 / 当前页面名
const breadcrumbs = computed(() => {
  if (!route.path || route.path === '/dashboard') return []
  const matched = route.matched || []
  const titles = matched
    .map((m) => m.meta?.title)
    .filter(Boolean)
  // 去掉与当前页重复的项，只保留目录层级
  const list = []
  titles.forEach((t, i) => {
    if (i === titles.length - 1) return
    list.push({ title: t, path: '' })
  })
  list.push({ title: route.meta?.title || '', path: route.path })
  return list
})

function refresh() {
  // 刷新当前页面：移除缓存后重新进入
  const { fullPath } = route
  router.replace({ path: '/redirect' + fullPath }).catch(() => location.reload())
}
</script>

<style scoped>
.navbar-left {
  flex: 1;
  height: inherit;
  display: flex;
  align-items: center;
  min-width: 0;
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
.breadcrumb {
  margin-left: 6px;
  font-size: 13px;
}
</style>
