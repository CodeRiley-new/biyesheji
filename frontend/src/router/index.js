import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ROLE } from '@/utils/dict'

/**
 * 路由表。
 *
 * meta 说明：
 *   title  —— 页面标题，用于文档标题与顶栏展示
 *   public —— true 表示无需登录
 *   icon   —— 侧边栏图标（Element Plus 图标组件名）
 *   menu   —— true 表示在侧边栏展示
 *   roles  —— 允许访问的角色；不写表示所有已登录用户可访问
 */
const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { title: '首页概览', icon: 'HomeFilled', menu: true }
      },
      {
        path: 'appointment',
        name: 'Appointment',
        component: () => import('@/views/AppointmentView.vue'),
        meta: { title: '预约管理', icon: 'Calendar', menu: true }
      },
      {
        path: 'elderly',
        name: 'Elderly',
        component: () => import('@/views/ElderlyView.vue'),
        meta: { title: '老人档案', icon: 'UserFilled', menu: true }
      },
      {
        path: 'package',
        name: 'ExamPackage',
        component: () => import('@/views/PackageView.vue'),
        meta: { title: '体检套餐', icon: 'Files', menu: true }
      },
      {
        path: 'schedule',
        name: 'Schedule',
        component: () => import('@/views/ScheduleView.vue'),
        meta: {
          title: '医护排班',
          icon: 'Clock',
          menu: true,
          roles: [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN, ROLE.DOCTOR]
        }
      },
      {
        path: 'health-record',
        name: 'HealthRecord',
        component: () => import('@/views/HealthRecordView.vue'),
        meta: { title: '体检报告', icon: 'Document', menu: true }
      },
      {
        path: 'exam-item',
        name: 'ExamItem',
        component: () => import('@/views/ExamItemView.vue'),
        meta: { title: '体检项目', icon: 'List', menu: true }
      },
      {
        path: 'health-trend',
        name: 'HealthTrend',
        component: () => import('@/views/HealthTrendView.vue'),
        meta: { title: '健康趋势', icon: 'TrendCharts', menu: true }
      },
      {
        path: 'review',
        name: 'Review',
        component: () => import('@/views/ReviewView.vue'),
        meta: { title: '服务评价', icon: 'Star', menu: true }
      },
      {
        path: 'user',
        name: 'User',
        component: () => import('@/views/UserView.vue'),
        meta: { title: '用户管理', icon: 'Setting', menu: true, roles: [ROLE.SYS_ADMIN] }
      },
      {
        path: 'ai-faq',
        name: 'AiFaq',
        component: () => import('@/views/FaqView.vue'),
        meta: { title: 'FAQ 知识库', icon: 'Collection', menu: true, roles: [ROLE.SYS_ADMIN] }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { title: '页面不存在', public: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * 导航守卫：
 *   1. 未登录访问受保护页面 → 跳登录页并记录来源
 *   2. 已登录但角色不匹配 → 跳首页
 */
router.beforeEach((to, from, next) => {
  document.title = to.meta.title
    ? `${to.meta.title} - 老年社区上门体检预约管理系统`
    : '老年社区上门体检预约管理系统'

  const userStore = useUserStore()

  if (to.meta.public) {
    if (to.path === '/login' && userStore.isLogin) {
      return next('/dashboard')
    }
    return next()
  }

  if (!userStore.isLogin) {
    return next({ path: '/login', query: { redirect: to.fullPath } })
  }

  // 角色校验
  const allowRoles = to.meta.roles
  if (allowRoles && allowRoles.length && !allowRoles.includes(userStore.role)) {
    return next('/dashboard')
  }

  next()
})

export default router
