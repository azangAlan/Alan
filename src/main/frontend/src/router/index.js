import { createRouter, createWebHistory } from 'vue-router'

const LOCAL_HOSTS = ['localhost', '127.0.0.1', '0.0.0.0']

function isLocalhostHostname() {
  try { return LOCAL_HOSTS.includes(window.location.hostname) }
  catch (e) { return false }
}

function hasLoggedInUser() {
  try {
    const raw = localStorage.getItem('user')
    if (!raw) return false
    const parsed = JSON.parse(raw)
    return !!(parsed && parsed.token)
  } catch (e) { return false }
}

const routes = [
  {
    path: '/',
    redirect: '/home'
  },
  {
    path: '/home',
    name: 'Home',
    component: () => import('@/views/Home.vue'),
    meta: { requiresAuth: false, title: '主页' }
  },
  {
    path: '/agent',
    name: 'AgentChat',
    component: () => import('@/views/AgentChat.vue'),
    meta: { requiresAuth: true, title: '智能对话' }
  },
  {
    path: '/knowledge',
    name: 'Knowledge',
    component: () => import('@/views/Knowledge.vue'),
    meta: { requiresLocalhost: true, requiresAuth: true, title: '知识库' }
  },
  {
    // ========== 锁定路由：任何未知路径 → /home ==========
    path: '/:pathMatch(.*)*',
    redirect: '/home'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// ========== 路由守卫（锁定跳转 + 权限 + 本机保护） ==========
router.beforeEach((to, from, next) => {
  const loggedIn = hasLoggedInUser()
  const isLocal = isLocalhostHostname()

  // ========== 锁定规则 A：任何未知路径 → 无条件 /home ==========
  //    (已通过 routes catchAll redirect: '/home' 兜底实现)

  // ========== 锁定规则 B：所有「首次进入网页级路径」都必须经过 /home ==========
  //    即：用户未登录 → 除 /home 外任何路径全部赶去 /home
  //    注意：已登录用户访问 / 或 /home 也停在 /home（不再反向跳 /agent）
  //          因为需求明确"每次进入网页都自动跳转home页面，做路由拦截锁定"
  if (!loggedIn && to.path !== '/home') {
    next('/home')
    return
  }

  // 1) /knowledge：必须本机 + 必须登录，缺一 → /home
  if (to.matched.some(r => r.meta.requiresLocalhost)) {
    if (!isLocal) { next('/home'); return }
    if (!loggedIn) { next('/home'); return }
  }

  // 2) /agent：必须登录，否则 → /home（与上方规则 B 重复，这里兜底保险）
  if (to.matched.some(r => r.meta.requiresAuth)) {
    if (!loggedIn) { next('/home'); return }
  }

  next()
})

// 页面标题
router.afterEach((to) => {
  if (to.meta?.title) {
    try { document.title = to.meta.title + ' · Industrial Agent' } catch (e) {}
  }
})

export default router
