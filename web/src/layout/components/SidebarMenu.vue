<template>
  <el-scrollbar>
    <el-menu
      :default-active="activePath"
      :collapse="!appStore.sidebarOpened"
      :unique-opened="appStore.theme.uniqueOpened"
      background-color="transparent"
      :collapse-transition="false"
      mode="vertical"
      router
      class="sidebar-menu"
    >
      <el-menu-item index="/dashboard">
        <el-icon><HomeFilled /></el-icon>
        <template #title>首页</template>
      </el-menu-item>
      <template v-for="menu in menus" :key="menu.id">
        <el-sub-menu v-if="menu.menuType === 'M' && visibleChildren(menu).length" :index="joinPath('', menu.path)">
          <template #title>
            <el-icon v-if="menu.icon"><component :is="menu.icon" /></el-icon>
            <span>{{ menu.menuName }}</span>
          </template>
          <el-menu-item v-for="child in visibleChildren(menu)" :key="child.id" :index="joinPath(menu.path, child.path)">
            <el-icon v-if="child.icon"><component :is="child.icon" /></el-icon>
            <template #title>{{ child.menuName }}</template>
          </el-menu-item>
        </el-sub-menu>
        <el-menu-item v-else-if="menu.menuType !== 'M' && menu.visible !== 1" :index="joinPath('', menu.path)">
          <el-icon v-if="menu.icon"><component :is="menu.icon" /></el-icon>
          <template #title>{{ menu.menuName }}</template>
        </el-menu-item>
      </template>
    </el-menu>
  </el-scrollbar>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAppStore } from '@/store/app'

const props = defineProps({
  menus: { type: Array, default: () => [] }
})

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()

const activePath = computed(() => route.path)

function visibleChildren(menu) {
  return (menu.children || []).filter((c) => c.menuType === 'C' && c.visible !== 1)
}

function joinPath(parent, child) {
  const p = (parent || '').replace(/\/+$/, '')
  const c = (child || '').replace(/^\/+/, '')
  if (!p) return '/' + c
  return p.startsWith('/') ? `${p}/${c}` : `/${p}/${c}`
}
</script>

<style scoped>
.sidebar-menu {
  border-right: none;
}
</style>
