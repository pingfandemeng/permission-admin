<template>
  <div class="settings-trigger">
    <el-tooltip content="主题设置" placement="bottom">
      <el-icon class="toolbar-icon" @click="visible = true"><Setting /></el-icon>
    </el-tooltip>
    <el-drawer v-model="visible" title="主题设置" :size="300" :destroy-on-close="false">
      <div class="settings-container">
        <el-divider content-position="left">侧边栏</el-divider>
        <el-space>
          <el-tooltip content="暗色侧栏" placement="top">
            <div class="settings-box-item item-left-dark" :class="{ active: theme.sidebarStyle === 'dark' }" @click="theme.sidebarStyle = 'dark'"></div>
          </el-tooltip>
          <el-tooltip content="亮色侧栏" placement="top">
            <div class="settings-box-item item-left-light" :class="{ active: theme.sidebarStyle === 'light' }" @click="theme.sidebarStyle = 'light'"></div>
          </el-tooltip>
        </el-space>

        <el-divider content-position="left">顶栏</el-divider>
        <el-space>
          <el-tooltip content="亮色顶栏" placement="top">
            <div class="settings-box-item item-top-light" :class="{ active: theme.headerStyle === 'light' }" @click="theme.headerStyle = 'light'"></div>
          </el-tooltip>
          <el-tooltip content="主题色顶栏" placement="top">
            <div class="settings-box-item item-top-theme" :class="{ active: theme.headerStyle === 'theme' }" @click="theme.headerStyle = 'theme'"></div>
          </el-tooltip>
        </el-space>

        <el-divider content-position="left">主题色</el-divider>
        <div class="theme-color-list">
          <span
            v-for="color in colors"
            :key="color"
            class="theme-color"
            :class="{ active: theme.primaryColor === color }"
            :style="{ backgroundColor: color }"
            @click="theme.primaryColor = color"
          ></span>
        </div>

        <el-divider content-position="left">布局</el-divider>
        <el-space>
          <el-tooltip content="纵向菜单" placement="top">
            <div class="settings-box-item item-vertical" :class="{ active: theme.layout === 'vertical' }" @click="theme.layout = 'vertical'"></div>
          </el-tooltip>
          <el-tooltip content="分栏菜单" placement="top">
            <div class="settings-box-item item-columns" :class="{ active: theme.layout === 'columns' }" @click="theme.layout = 'columns'">
              <div class="columns-tips-box"></div>
              <div class="columns-sub-menu"></div>
            </div>
          </el-tooltip>
          <el-tooltip content="横向菜单" placement="top">
            <div class="settings-box-item item-transverse" :class="{ active: theme.layout === 'transverse' }" @click="theme.layout = 'transverse'"></div>
          </el-tooltip>
        </el-space>

        <el-divider content-position="left">界面</el-divider>
        <div class="switch-row">
          <span>暗黑模式</span>
          <el-switch v-model="theme.dark" />
        </div>
        <div class="switch-row">
          <span>菜单手风琴</span>
          <el-switch v-model="theme.uniqueOpened" />
        </div>
        <div class="switch-row">
          <span>显示 Logo</span>
          <el-switch v-model="theme.isLogo" />
        </div>
        <div class="switch-row">
          <span>显示面包屑</span>
          <el-switch v-model="theme.isBreadcrumb" />
        </div>
        <div class="switch-row">
          <span>多标签页</span>
          <el-switch v-model="theme.isTabsView" />
        </div>
        <div class="switch-row">
          <span>标签页缓存</span>
          <el-switch v-model="theme.isTabsCache" :disabled="!theme.isTabsView" />
        </div>
        <div class="switch-row">
          <span>标签页样式</span>
          <el-radio-group v-model="theme.tabsStyle" size="small" :disabled="!theme.isTabsView">
            <el-radio-button label="style-1">样式一</el-radio-button>
            <el-radio-button label="style-2">样式二</el-radio-button>
          </el-radio-group>
        </div>

        <el-divider />
        <el-alert title="主题配置保存在本地浏览器，刷新后依然生效" type="info" :closable="false" />
        <div class="config-btn">
          <el-button type="primary" size="default" @click="copyConfig">复制配置</el-button>
          <el-button type="info" size="default" @click="resetConfig">恢复默认</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { Setting } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useAppStore } from '@/store/app'

const appStore = useAppStore()
const visible = ref(false)
const theme = computed(() => appStore.theme)

const colors = [
  '#409eff', '#0BB2D4', '#3E8EF7', '#11C26D', '#17B3A3', '#667AFA',
  '#997B71', '#9463F7', '#757575', '#EB6709', '#F74584', '#FCB900', '#FF4C52'
]

function copyConfig() {
  const text = JSON.stringify(theme.value, null, 2)
  navigator.clipboard?.writeText(text).then(() => ElMessage.success('配置已复制')).catch(() => ElMessage.warning('复制失败'))
}

function resetConfig() {
  appStore.resetTheme()
  ElMessage.success('已恢复默认主题')
}
</script>

<style scoped>
.settings-trigger {
  display: inline-flex;
  align-items: center;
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
.settings-container {
  padding: 0 4px 20px;
  color: var(--el-text-color-regular);
}
.settings-container :deep(.el-divider__text) {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.settings-box-item {
  position: relative;
  width: 50px;
  height: 35px;
  margin: 0 20px 20px 0;
  background-color: rgb(240 242 245);
  border-radius: 3px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.15);
  cursor: pointer;
}
.settings-box-item.active::after {
  content: '';
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background-color: var(--el-color-primary);
  position: absolute;
  left: 50%;
  bottom: -12px;
  transform: translateX(-50%);
}
.item-left-light::before,
.item-left-dark::before,
.item-vertical::before {
  position: absolute;
  top: 0;
  left: 0;
  width: 33%;
  height: 100%;
  content: '';
  border-top-left-radius: 3px;
  border-bottom-left-radius: 3px;
}
.item-left-light::before { background-color: #fff; }
.item-left-dark::before { background-color: #000; }
.item-top-light::before,
.item-top-theme::before,
.item-transverse::before {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 33%;
  content: '';
  border-top-left-radius: 3px;
  border-top-right-radius: 3px;
}
.item-top-light::before { background-color: #fff; }
.item-top-theme::before { background-color: var(--el-color-primary); }
.item-transverse::before { background-color: #333; }
.item-vertical::before { background-color: #000; }
.item-columns::before {
  position: absolute;
  top: 0;
  left: 0;
  width: 20%;
  height: 100%;
  background-color: #000;
  content: '';
  border-top-left-radius: 3px;
  border-bottom-left-radius: 3px;
}
.item-columns .columns-tips-box {
  position: relative;
  top: 0;
  left: 20%;
  background-color: #333;
  height: 30%;
  width: 83%;
  border-top-right-radius: 3px;
}
.item-columns .columns-sub-menu {
  position: relative;
  width: 18%;
  top: 0;
  left: 20%;
  background-color: #999;
  height: 70%;
}
.theme-color-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}
.theme-color {
  width: 20px;
  height: 20px;
  border-radius: 2px;
  cursor: pointer;
  position: relative;
  display: inline-block;
}
.theme-color.active::after {
  content: '';
  position: absolute;
  width: 8px;
  height: 4px;
  border-left: 2px solid #fff;
  border-bottom: 2px solid #fff;
  transform: rotate(-45deg);
  left: 5px;
  top: 5px;
}
.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 36px;
  font-size: 13px;
}
.config-btn {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}
.config-btn .el-button {
  width: 100%;
  margin-left: 0;
}
</style>
