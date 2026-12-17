import { useUserStore } from '@/store/user'

/**
 * v-permission="['system:user:add']" 或 v-permission="'system:user:add'"
 * 无权限时移除元素（前端仅控制体验，后端必须再校验一次）
 */
export function setupPermissionDirective(app) {
  app.directive('permission', {
    mounted(el, binding) {
      const userStore = useUserStore()
      const value = binding.value
      const need = Array.isArray(value) ? value : [value]
      const ok = userStore.hasPerm(need)
      if (!ok && el.parentNode) {
        el.parentNode.removeChild(el)
      }
    }
  })
}
