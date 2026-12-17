import { defineStore } from 'pinia'
import { reactive, ref, watch } from 'vue'

const THEME_KEY = 'permission_admin_theme'

export const defaultTheme = {
  sidebarStyle: 'dark',
  headerStyle: 'light',
  primaryColor: '#409eff',
  layout: 'vertical',
  uniqueOpened: true,
  isLogo: true,
  isBreadcrumb: true,
  isTabsView: true,
  isTabsCache: true,
  tabsStyle: 'style-1',
  dark: false
}

function loadTheme() {
  try {
    const saved = JSON.parse(localStorage.getItem(THEME_KEY) || '{}')
    return { ...defaultTheme, ...saved }
  } catch (e) {
    return { ...defaultTheme }
  }
}

export const useAppStore = defineStore('app', () => {
  // 侧栏是否展开（默认展开，不持久化）
  const sidebarOpened = ref(true)
  const theme = reactive(loadTheme())

  watch(
    () => JSON.stringify(theme),
    () => {
      try {
        localStorage.setItem(THEME_KEY, JSON.stringify(theme))
      } catch (e) {
        // 存储失败忽略
      }
      applyTheme(theme)
    }
  )
  applyTheme(theme)

  function resetTheme() {
    Object.assign(theme, defaultTheme)
  }

  return { sidebarOpened, theme, resetTheme }
})

/** 主题色转浅/深色阶（对齐 Element Plus 的 --el-color-primary-light-N / dark-N） */
function hexToRgb(hex) {
  const s = hex.replace('#', '')
  const n = parseInt(s, 16)
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255]
}
function toHex(rgb) {
  return '#' + rgb.map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('')
}
export function lightenHex(hex, level) {
  return toHex(hexToRgb(hex).map((v) => v + (255 - v) * level))
}
export function darkenHex(hex, level) {
  return toHex(hexToRgb(hex).map((v) => v * (1 - level)))
}

export function applyTheme(theme) {
  const root = document.documentElement
  root.style.setProperty('--el-color-primary', theme.primaryColor)
  for (let i = 1; i <= 9; i++) {
    root.style.setProperty(`--el-color-primary-light-${i}`, lightenHex(theme.primaryColor, i / 10))
    root.style.setProperty(`--el-color-primary-dark-${i}`, darkenHex(theme.primaryColor, i / 10))
  }
  if (theme.dark) {
    root.classList.add('dark')
  } else {
    root.classList.remove('dark')
  }
}
