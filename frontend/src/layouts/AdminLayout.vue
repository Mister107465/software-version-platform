<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const menus = [
  { path: '/admin/dashboard', title: '管理概览', icon: 'DataBoard', perms: ['dashboard:view'] },
  { path: '/admin/softwares', title: '软件与版本', icon: 'Box', perms: ['version:write', 'version:review', 'version:publish'] },
  { path: '/admin/reviews', title: '审核工作台', icon: 'Stamp', perms: ['version:review', 'version:publish'] },
  { path: '/admin/dependencies', title: '依赖管理', icon: 'Files', perms: ['dep:write', 'dep:publish'] },
  { path: '/admin/conflicts', title: '不兼容规则', icon: 'WarningFilled', perms: ['dep:write'] },
  { path: '/admin/sources', title: '分发源', icon: 'Connection', perms: ['source:manage'] },
  { path: '/admin/users', title: '用户管理', icon: 'User', perms: ['user:manage'] },
  { path: '/admin/roles', title: '角色权限', icon: 'Key', perms: ['role:manage'] },
  { path: '/admin/audit', title: '审计日志', icon: 'Document', perms: ['audit:read'] }
]
const visibleMenus = computed(() => menus.filter((m) => auth.hasAny(m.perms)))
const activeMenu = computed(() => {
  if (route.path.startsWith('/admin/softwares')) return '/admin/softwares'
  if (route.path.startsWith('/admin/dependencies')) return '/admin/dependencies'
  return route.path
})

onMounted(() => {
  if (auth.isLoggedIn && !auth.user) {
    auth.fetchMe().catch(() => {})
  }
})

async function logout() {
  try {
    await ElMessageBox.confirm('确定退出当前账号吗？', '退出登录', { type: 'warning' })
  } catch {
    return
  }
  await auth.logout()
  router.push('/login')
}
</script>

<template>
  <div class="admin-shell">
    <aside class="admin-side">
      <router-link to="/" class="side-brand">
        <span class="side-logo">云</span>
        <span>
          <strong>云帆版本站</strong>
          <small>管理后台</small>
        </span>
      </router-link>
      <div class="side-section">平台管理</div>
      <el-menu :default-active="activeMenu" router class="side-menu" background-color="transparent"
               text-color="#b6c4da" active-text-color="#ffffff">
        <el-menu-item v-for="m in visibleMenus" :key="m.path" :index="m.path">
          <el-icon><component :is="m.icon" /></el-icon>
          <span>{{ m.title }}</span>
        </el-menu-item>
      </el-menu>
      <div class="side-footer">
        <router-link to="/" class="back-link">
          <el-icon><Back /></el-icon> 返回前台首页
        </router-link>
      </div>
    </aside>

    <div class="admin-body">
      <header class="admin-top">
        <div>
          <div class="top-title">{{ route.meta.title }}</div>
          <div class="top-crumb">管理后台 / {{ route.meta.title }}</div>
        </div>
        <el-dropdown trigger="click">
          <span class="top-user">
            <span class="top-avatar">{{ (auth.user?.nickname || auth.user?.username || '?').slice(0, 1).toUpperCase() }}</span>
            <span class="top-name">{{ auth.user?.nickname || auth.user?.username }}</span>
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="router.push('/')">前台首页</el-dropdown-item>
              <el-dropdown-item @click="router.push('/profile')">个人中心</el-dropdown-item>
              <el-dropdown-item divided @click="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </header>
      <main class="admin-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
  background: #f3f6fb;
}
.admin-side {
  width: 232px;
  flex-shrink: 0;
  background: linear-gradient(180deg, #0d1b2f 0%, #122744 100%);
  color: #fff;
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  height: 100vh;
}
.side-brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 22px 20px 18px;
  color: #fff;
}
.side-logo {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #2f7df6, #13b8a6);
  font-weight: 800;
  font-size: 18px;
}
.side-brand strong {
  display: block;
  font-size: 16px;
  letter-spacing: 1px;
}
.side-brand small {
  font-size: 11px;
  color: #8ba3c4;
  letter-spacing: 2px;
}
.side-section {
  font-size: 11px;
  letter-spacing: 2px;
  color: #6f88a9;
  padding: 14px 22px 8px;
}
.side-menu {
  border-right: none;
  flex: 1;
  overflow-y: auto;
  padding: 4px 10px;
}
.side-menu :deep(.el-menu-item) {
  height: 44px;
  line-height: 44px;
  border-radius: 10px;
  margin-bottom: 4px;
  font-size: 14px;
}
.side-menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.07);
}
.side-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(90deg, rgba(47, 125, 246, 0.95), rgba(19, 184, 166, 0.75));
  color: #fff !important;
  font-weight: 600;
  box-shadow: 0 8px 18px rgba(31, 111, 235, 0.3);
}
.side-footer {
  padding: 16px 20px 22px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
}
.back-link {
  color: #8ba3c4;
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.back-link:hover {
  color: #fff;
}
.admin-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.admin-top {
  height: 68px;
  background: #fff;
  border-bottom: 1px solid var(--vp-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
  position: sticky;
  top: 0;
  z-index: 20;
}
.top-title {
  font-size: 17px;
  font-weight: 700;
}
.top-crumb {
  font-size: 11.5px;
  color: var(--vp-muted);
  margin-top: 2px;
}
.top-user {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}
.top-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
}
.top-name {
  font-size: 14px;
}
.admin-main {
  padding: 24px 28px 40px;
  flex: 1;
  min-width: 0;
}
@media (max-width: 900px) {
  .admin-side {
    width: 74px;
  }
  .side-brand span:not(.side-logo), .side-section, .side-menu span, .side-footer {
    display: none;
  }
  .side-menu {
    padding: 8px;
  }
  .admin-main {
    padding: 16px;
  }
}
</style>

