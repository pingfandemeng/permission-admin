<template>
  <el-main class="layout-main">
    <el-scrollbar class="layout-scrollbar">
      <div class="layout-card">
        <router-view v-slot="{ Component, route: r }">
          <keep-alive v-if="appStore.theme.isTabsCache" :include="cachedNames">
            <component :is="Component" :key="r.fullPath" />
          </keep-alive>
          <component :is="Component" v-else :key="r.fullPath" />
        </router-view>
      </div>
    </el-scrollbar>
  </el-main>
</template>

<script setup>
import { computed } from 'vue'
import { useAppStore } from '@/store/app'
import { useTabsStore } from '@/store/tabs'

const appStore = useAppStore()
const tabsStore = useTabsStore()

// keep-alive 只缓存标签页仍打开的组件
const cachedNames = computed(() => tabsStore.cachedViews)
</script>

<style scoped>
.layout-main {
  padding: 0 !important;
  overflow: hidden;
  width: 100%;
  flex: 1;
  min-height: 0;
  background-color: var(--theme-main-bg-color);
}
</style>
