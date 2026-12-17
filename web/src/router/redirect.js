import { defineComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'

/**
 * 刷新中转页：访问 /redirect/xxx 时立刻跳回 /xxx，
 * 用于在 keep-alive 场景下强制重建页面组件。
 */
export default defineComponent({
  name: 'RedirectPage',
  setup() {
    const route = useRoute()
    const router = useRouter()
    const path = route.params.path
    const target = Array.isArray(path) ? '/' + path.join('/') : '/' + path
    router.replace({ path: target, query: route.query })
    return () => null
  }
})
