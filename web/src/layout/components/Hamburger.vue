<template>
  <el-tooltip :content="appStore.sidebarOpened ? '收起菜单' : '展开菜单'" placement="bottom">
    <el-icon class="toolbar-icon" @click="appStore.sidebarOpened = !appStore.sidebarOpened">
      <Expand v-if="!appStore.sidebarOpened" />
      <Fold v-else />
    </el-icon>
  </el-tooltip>
</template>

<script setup>
import { Expand, Fold } from '@element-plus/icons-vue'
import { useAppStore } from '@/store/app'

const appStore = useAppStore()
</script>

<style scoped>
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
</style>
