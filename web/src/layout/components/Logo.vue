<template>
  <div v-if="appStore.sidebarOpened || showFull" class="sidebar-logo" :class="{ 'sidebar-logo-full': showFull }">
    <el-icon class="logo-icon"><Lock /></el-icon>
    <span class="logo-title">权限管理系统</span>
  </div>
  <div v-else class="sidebar-logo sidebar-logo-mini">
    <el-icon class="logo-icon"><Lock /></el-icon>
  </div>
</template>

<script setup>
import { Lock } from '@element-plus/icons-vue'
import { useAppStore } from '@/store/app'

defineProps({
  showFull: { type: Boolean, default: false }
})
const appStore = useAppStore()
</script>

<style scoped>
.sidebar-logo {
  width: 100%;
  height: var(--theme-header-height);
  line-height: var(--theme-header-height);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: rgb(0 21 41 / 2%) 0 1px 4px;
  color: var(--theme-logo-text-color);
  font-size: 17px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex-shrink: 0;
}
.sidebar-logo-full {
  width: 230px !important;
}
.logo-icon {
  font-size: 20px;
  margin-right: 8px;
}
.logo-title {
  letter-spacing: 1px;
}
.sidebar-logo-mini .logo-icon {
  margin-right: 0;
}
</style>
