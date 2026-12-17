import { defineStore } from 'pinia'
import { reactive, toRefs } from 'vue'

/**
 * 多标签页 store：记录已访问页面，供 Tabs 组件展示与 keep-alive 缓存
 */
export const useTabsStore = defineStore('tabs', () => {
  const state = reactive({
    visitedViews: [],
    cachedViews: []
  })

  function addView(route) {
    if (!route || !route.name) return
    if (state.visitedViews.some((v) => v.fullPath === route.fullPath)) return
    state.visitedViews.push({
      fullPath: route.fullPath,
      path: route.path,
      name: route.name,
      title: route.meta?.title || '未命名',
      affix: !!route.meta?.affix,
      meta: { ...route.meta }
    })
  }

  /** 刷新当前页：把页面从缓存白名单移除（组件将被重建） */
  function removeCachedView(name) {
    const i = state.cachedViews.indexOf(name)
    if (i > -1) state.cachedViews.splice(i, 1)
  }

  function addCachedView(route) {
    const name = route?.name
    if (!name) return
    if (!state.cachedViews.includes(name)) state.cachedViews.push(name)
  }

  function delView(fullPath) {
    const idx = state.visitedViews.findIndex((v) => v.fullPath === fullPath)
    if (idx > -1) {
      const [removed] = state.visitedViews.splice(idx, 1)
      const ci = state.cachedViews.indexOf(removed.name)
      if (ci > -1) state.cachedViews.splice(ci, 1)
    }
  }

  function delOthersViews(fullPath) {
    state.visitedViews = state.visitedViews.filter((v) => v.affix || v.fullPath === fullPath)
    const keep = state.visitedViews.map((v) => v.name)
    state.cachedViews = state.cachedViews.filter((n) => keep.includes(n))
  }

  function delAllViews() {
    state.visitedViews = state.visitedViews.filter((v) => v.affix)
    const keep = state.visitedViews.map((v) => v.name)
    state.cachedViews = state.cachedViews.filter((n) => keep.includes(n))
  }

  function clear() {
    state.visitedViews = []
    state.cachedViews = []
  }

  return { ...toRefs(state), addView, addCachedView, removeCachedView, delView, delOthersViews, delAllViews, clear }
})
