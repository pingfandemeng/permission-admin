<template>
  <div class="tabs-container">
    <div class="tabs-item">
      <el-tabs
        v-model="activeTabName"
        :class="tabsStyleClass"
        @tab-click="onTabClick"
        @tab-remove="onTabRemove"
      >
        <el-tab-pane
          v-for="tab in tabsStore.visitedViews"
          :key="tab.fullPath"
          :label="tab.title"
          :name="tab.fullPath"
          :closable="!tab.affix"
        >
          <template #label>
            <el-dropdown
              trigger="contextmenu"
              placement="bottom-end"
              @command="(cmd) => onCommand(cmd, tab)"
            >
              <span class="tab-label">{{ tab.title }}</span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="close" :disabled="tab.affix">关闭</el-dropdown-item>
                  <el-dropdown-item command="closeOthers">关闭其他</el-dropdown-item>
                  <el-dropdown-item command="closeAll">关闭全部</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-tab-pane>
      </el-tabs>
    </div>
    <el-dropdown class="tabs-action" trigger="click" placement="bottom-end" @command="onAction">
      <span class="tabs-action-btn"><el-icon><ArrowDown /></el-icon></span>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item command="close" :disabled="currentTab?.affix">关闭当前</el-dropdown-item>
          <el-dropdown-item command="closeOthers">关闭其他</el-dropdown-item>
          <el-dropdown-item command="closeAll">关闭全部</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown } from '@element-plus/icons-vue'
import { useTabsStore } from '@/store/tabs'
import { useAppStore } from '@/store/app'

const route = useRoute()
const router = useRouter()
const tabsStore = useTabsStore()
const appStore = useAppStore()

const activeTabName = ref('')
const tabsStyleClass = computed(() => 'tabs-item-' + appStore.theme.tabsStyle)

const currentTab = computed(() => tabsStore.visitedViews.find((v) => v.fullPath === route.fullPath))

function initTabs() {
  // 固定标签：首页
  tabsStore.addView({
    fullPath: '/dashboard',
    path: '/dashboard',
    name: 'Dashboard',
    meta: { title: '首页', affix: true }
  })
  tabsStore.addCachedView({ name: 'Dashboard' })
}

function addCurrent() {
  if (!route.name) return
  tabsStore.addView(route)
  tabsStore.addCachedView(route)
  activeTabName.value = route.fullPath
}

function onTabClick(tab) {
  if (tab.paneName) router.push(tab.paneName)
}

function onTabRemove(fullPath) {
  const tab = tabsStore.visitedViews.find((v) => v.fullPath === fullPath)
  if (!tab) return
  closeTab(tab)
}

function closeTab(tab) {
  if (tab.affix) return
  const isCurrent = tab.fullPath === route.fullPath
  tabsStore.delView(tab.fullPath)
  if (isCurrent) {
    const last = tabsStore.visitedViews.slice(-1)[0]
    router.push(last ? last.fullPath : '/dashboard')
  }
}

function onCommand(cmd, tab) {
  switch (cmd) {
    case 'close':
      closeTab(tab)
      break
    case 'closeOthers':
      tabsStore.delOthersViews(tab.fullPath)
      if (tab.fullPath !== route.fullPath) router.push(tab.fullPath)
      break
    case 'closeAll':
      tabsStore.delAllViews()
      router.push('/dashboard')
      break
  }
}

function onAction(cmd) {
  onCommand(cmd, currentTab.value || { fullPath: route.fullPath, affix: false })
}

watch(
  () => route.fullPath,
  () => addCurrent(),
  { immediate: false }
)

onMounted(() => {
  initTabs()
  addCurrent()
})
</script>

<style scoped>
.tabs-container {
  display: flex;
  position: relative;
  z-index: 6;
  height: 40px;
  background-color: var(--el-bg-color);
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.tabs-item {
  flex: 1;
  overflow: hidden;
}
.tabs-item :deep(.el-tabs__header) {
  margin: 0;
}
.tabs-item :deep(.el-tabs__nav-wrap) {
  padding: 0 30px;
}
.tabs-item :deep(.el-tabs__nav-prev),
.tabs-item :deep(.el-tabs__nav-next) {
  padding: 0 10px;
  line-height: 38px;
  border-right: var(--el-border-color-extra-light) 1px solid;
}
.tabs-item :deep(.el-tabs__active-bar) {
  height: 0;
}
.tabs-item :deep(.el-tabs__item) {
  height: 38px;
  line-height: 38px;
  padding: 0 15px !important;
  border-right: var(--el-border-color-extra-light) 1px solid;
  user-select: none;
  color: #8c8c8c;
}
.tabs-item :deep(.el-tabs__item) .el-icon {
  border-radius: 50%;
}
.tabs-item-style-1 :deep(.el-tabs__item)::before {
  content: '';
  width: 9px;
  height: 9px;
  margin-right: 8px;
  display: inline-block;
  background-color: #ddd;
  border-radius: 50%;
}
.tabs-item-style-1 :deep(.el-tabs__item.is-active) {
  color: var(--el-color-primary);
  background-color: var(--el-color-primary-light-9);
  border-bottom: var(--el-border-color-light) 2px solid;
}
.tabs-item-style-1 :deep(.el-tabs__item.is-active)::before {
  background-color: var(--el-color-primary);
}
.tabs-item-style-2 :deep(.el-tabs__item) {
  border-right: none;
}
.tabs-item-style-2 :deep(.el-tabs__item:hover) {
  border-bottom: var(--el-color-primary) 2px solid;
}
.tabs-item-style-2 :deep(.el-tabs__item.is-active) {
  color: var(--el-color-primary) !important;
  background-color: var(--el-color-primary-light-9) !important;
  border-bottom: var(--el-color-primary) 2px solid;
}
.tabs-container :deep(.el-tabs__item:hover) {
  color: #444;
  background: rgba(0, 0, 0, 0.02);
}
.tabs-container :deep(.el-tabs__item.is-active .tab-label) {
  color: var(--el-color-primary);
}
.tab-label {
  font-size: 13px;
}
.tabs-action {
  height: 40px;
  line-height: 40px;
  box-sizing: border-box;
  padding: 0 12px;
  align-items: center;
  cursor: pointer;
  color: #666;
  border-left: var(--el-border-color-extra-light) 1px solid;
  border-bottom: var(--el-border-color-light) 2px solid;
}
</style>
