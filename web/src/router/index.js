import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/store/user'
import { useTabsStore } from '@/store/tabs'
import { getMe } from '@/api/auth'
import Layout from '@/layout/index.vue'

// 静态路由：登录、404、根布局
export const staticRoutes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    name: 'Root',
    component: Layout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页', icon: 'HomeFilled', affix: true }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/index.vue'),
        meta: { title: '个人中心', hidden: true }
      }
    ]
  },
  {
    path: '/redirect',
    component: Layout,
    meta: { title: '刷新', hidden: true },
    children: [
      {
        path: '/redirect/:path(.*)',
        name: 'RedirectPage',
        component: () => import('./redirect.js'),
        meta: { title: '刷新', hidden: true }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/404.vue'),
    meta: { title: '404', public: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes,
  scrollBehavior: () => ({ top: 0 })
})

// 动态路由注册的组件映射：component 字段 'system/user/index' → views/system/user/index.vue
const viewModules = import.meta.glob('/src/views/**/*.vue')

function resolveComponent(component) {
  if (!component) return () => import('@/views/error/404.vue')
  const key = `/src/views/${component.replace(/^\/+/, '')}.vue`
  if (viewModules[key]) return viewModules[key]
  console.warn('[router] 未找到组件:', component)
  return () => import('@/views/error/404.vue')
}

/**
 * 把后端返回的菜单树（M/C）转成路由对象并 addRoute
 */
function routeNameOf(path) {
  const r = router.getRoutes().find((x) => x.path === path)
  return r?.name
}

// 记录动态路由的移除函数，切换账号/重新登录时清理，避免残留上一个用户的菜单路由
const dynamicRouteRemovers = []

export function resetDynamicRoutes() {
  while (dynamicRouteRemovers.length) {
    const remove = dynamicRouteRemovers.pop()
    try {
      remove()
    } catch {
      // 忽略重复清理
    }
  }
}

export function generateRoutes(menus) {
  resetDynamicRoutes()
  const routes = []
  menus.forEach((menu) => {
    if (menu.menuType === 'M') {
      const children = (menu.children || [])
        .filter((c) => c.menuType === 'C')
        .map((c) => buildMenuRoute(c))
      if (children.length) {
        const basePath = normalizePath(menu.path)
        const firstChildPath = children[0].path || ''
        const redirect = firstChildPath.startsWith('/')
          ? firstChildPath
          : `${basePath}/${relativePath(firstChildPath)}`.replace(/\/+/g, '/')
        routes.push({
          path: basePath,
          name: `Dir_${menu.id}`,
          component: Layout,
          redirect,
          children: children.map((c) => ({ ...c, path: relativePath(c.path) })),
          meta: { title: menu.menuName, icon: menu.icon }
        })
      }
    } else if (menu.menuType === 'C') {
      // 顶层菜单（无父目录）
      routes.push({
        path: '/',
        name: `Top_${menu.id}`,
        component: Layout,
        children: [{ ...buildMenuRoute(menu), path: relativePath(menu.path) }]
      })
    }
  })
  routes.forEach((route) => {
    dynamicRouteRemovers.push(router.addRoute(route))
  })
  return routes
}

function buildMenuRoute(menu) {
  return {
    path: menu.path,
    name: menu.menuName,
    component: resolveComponent(menu.component),
    meta: {
      title: menu.menuName,
      icon: menu.icon,
      menuId: menu.id,
      hidden: menu.visible === 1
    }
  }
}

function normalizePath(path) {
  if (!path) return '/'
  return path.startsWith('/') ? path : `/${path}`
}

function relativePath(path) {
  if (!path) return ''
  return path.replace(/^\/+/, '')
}

// 守卫：已登录但还没拉取用户信息 → 先拉取并生成路由；未登录 → 跳登录
router.beforeEach(async (to, from, next) => {
  const userStore = useUserStore()
  // 未登录：仅放行 public 路由，其余跳登录
  if (!userStore.token) {
    if (to.meta.public) return next()
    return next({ path: '/login', query: { redirect: to.fullPath } })
  }
  // 已登录：首次进入或刷新后，用户信息为空 → 先拉取并注册动态路由
  if (!userStore.userInfo || !userStore.userInfo.id) {
    try {
      const me = await getMe()
      userStore.setSession(me)
      // 刷新后恢复强制改密状态，否则可通过刷新绕过首次改密
      userStore.setNeedChangePwd(!!me.needChangePwd, '')
      generateRoutes(me.menus || [])
      // 注册完成后重新解析当前地址（此时 to 可能还是兜底 404，重导航后命中真实路由）
      return next({ path: to.path, query: to.query, hash: to.hash, replace: true })
    } catch (e) {
      userStore.clearSession()
      if (to.meta.public) return next()
      return next({ path: '/login', query: { redirect: to.fullPath } })
    }
  }
  // 强制改密：未改密前只能停留在登录页（展示不可关闭的改密弹窗）
  if (userStore.needChangePwd && to.path !== '/login') {
    return next({ path: '/login' })
  }
  // 已登录时访问登录页 → 回首页（强制改密时需留在登录页）
  if (to.path === '/login') {
    if (userStore.needChangePwd) return next()
    return next({ path: '/dashboard' })
  }
  // 访问 /redirect/xxx → 清掉 keep-alive 缓存后回到 /xxx 重新创建组件
  if (to.path.startsWith('/redirect')) {
    const target = to.path.replace(/^\/redirect/, '') || '/dashboard'
    const tabsStore = useTabsStore()
    const hit = tabsStore.visitedViews.find((v) => v.path === target)
    const name = hit?.name || routeNameOf(target)
    if (name) tabsStore.removeCachedView(name)
    setTimeout(() => {
      if (name && tabsStore.visitedViews.some((v) => v.path === target)) tabsStore.addCachedView({ name })
    }, 0)
    return next({ path: target, query: to.query })
  }
  next()
})

router.afterEach((to) => {
  document.title = to.meta?.title ? `${to.meta.title} - 权限管理系统` : '权限管理系统'
})

export default router
