import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: () => import('@/layouts/AppLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/Home.vue'), meta: { title: '首页' } },
      { path: 'softwares', name: 'softwares', component: () => import('@/views/SoftwareList.vue'), meta: { title: '软件版本' } },
      { path: 'softwares/:id', name: 'software-detail', component: () => import('@/views/SoftwareDetail.vue'), meta: { title: '软件详情' } },
      { path: 'versions/:id', name: 'version-detail', component: () => import('@/views/VersionDetail.vue'), meta: { title: '版本详情' } },
      { path: 'dependencies', name: 'dependencies', component: () => import('@/views/DependencyList.vue'), meta: { title: '依赖库' } },
      { path: 'dependencies/:id', name: 'dependency-detail', component: () => import('@/views/DependencyDetail.vue'), meta: { title: '依赖详情' } },
      { path: 'profile', name: 'profile', component: () => import('@/views/Profile.vue'), meta: { title: '个人中心', requiresAuth: true } },
      { path: 'instances', name: 'instances', component: () => import('@/views/Instances.vue'), meta: { title: '我的实例', requiresAuth: true } },
      { path: 'instances/new', name: 'instance-create', component: () => import('@/views/InstanceCreate.vue'), meta: { title: '创建实例', requiresAuth: true } },
      { path: 'instances/:id', name: 'instance-detail', component: () => import('@/views/InstanceWorkbench.vue'), meta: { title: '实例工作台', requiresAuth: true } },
      { path: 'logs/:id', name: 'log-detail', component: () => import('@/views/LogDetail.vue'), meta: { title: '日志诊断详情', requiresAuth: true } }
    ]
  },
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { title: '登录' } },
  { path: '/register', name: 'register', component: () => import('@/views/Register.vue'), meta: { title: '注册' } },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      { path: '', redirect: '/admin/dashboard' },
      { path: 'dashboard', name: 'admin-dashboard', component: () => import('@/views/admin/Dashboard.vue'), meta: { title: '管理概览', permissions: ['dashboard:view'] } },
      { path: 'softwares', name: 'admin-softwares', component: () => import('@/views/admin/Softwares.vue'), meta: { title: '软件与版本', permissions: ['version:write', 'version:review', 'version:publish'] } },
      { path: 'softwares/:id/versions', name: 'admin-versions', component: () => import('@/views/admin/Versions.vue'), meta: { title: '版本列表', permissions: ['version:write', 'version:review', 'version:publish'] } },
      { path: 'versions/:id/edit', name: 'admin-version-edit', component: () => import('@/views/admin/VersionEdit.vue'), meta: { title: '版本详情与编辑', permissions: ['version:write', 'version:review', 'version:publish'] } },
      { path: 'reviews', name: 'admin-reviews', component: () => import('@/views/admin/Reviews.vue'), meta: { title: '审核工作台', permissions: ['version:review', 'version:publish'] } },
      { path: 'dependencies', name: 'admin-dependencies', component: () => import('@/views/admin/Dependencies.vue'), meta: { title: '依赖管理', permissions: ['dep:write', 'dep:publish'] } },
      { path: 'dependencies/:id', name: 'admin-dep-detail', component: () => import('@/views/admin/DepDetail.vue'), meta: { title: '依赖包详情', permissions: ['dep:write', 'dep:publish'] } },
      { path: 'conflicts', name: 'admin-conflicts', component: () => import('@/views/admin/Conflicts.vue'), meta: { title: '不兼容规则', permissions: ['dep:write'] } },
      { path: 'sources', name: 'admin-sources', component: () => import('@/views/admin/Sources.vue'), meta: { title: '分发源', permissions: ['source:manage'] } },
      { path: 'users', name: 'admin-users', component: () => import('@/views/admin/Users.vue'), meta: { title: '用户管理', permissions: ['user:manage'] } },
      { path: 'roles', name: 'admin-roles', component: () => import('@/views/admin/Roles.vue'), meta: { title: '角色权限', permissions: ['role:manage'] } },
      { path: 'audit', name: 'admin-audit', component: () => import('@/views/admin/Audit.vue'), meta: { title: '审计日志', permissions: ['audit:read'] } }
    ]
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFound.vue'), meta: { title: '页面不存在' } }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  document.title = `${to.meta.title || '首页'} · 云帆版本站`
  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (auth.isLoggedIn && !auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.permissions) {
    const required = to.meta.permissions as string[]
    if (!auth.hasAny(required)) {
      return { path: '/admin/dashboard' }
    }
  }
  if (to.path === '/admin/dashboard' && !auth.has('dashboard:view')) {
    if (auth.has('user:manage')) return '/admin/users'
    if (auth.has('role:manage')) return '/admin/roles'
    if (auth.has('audit:read')) return '/admin/audit'
    return '/'
  }
  return true
})

export default router
