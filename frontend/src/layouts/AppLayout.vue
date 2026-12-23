<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const mobileOpen = ref(false)

onMounted(async () => {
  if (auth.isLoggedIn) {
    try {
      await auth.fetchMe()
    } catch {
      // 令牌失效时由拦截器跳转登录
    }
  }
})

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定退出当前账号吗？', '退出登录', { type: 'warning' })
  } catch {
    return
  }
  await auth.logout()
  router.push('/')
}
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <div class="header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">
            <svg viewBox="0 0 64 64" width="34" height="34" aria-hidden="true">
              <defs>
                <linearGradient id="brandGrad" x1="0" y1="0" x2="1" y2="1">
                  <stop offset="0" stop-color="#1f6feb" />
                  <stop offset="1" stop-color="#13b8a6" />
                </linearGradient>
              </defs>
              <rect width="64" height="64" rx="15" fill="url(#brandGrad)" />
              <path d="M14 40c7-7 12-7 18 0s11 7 18 0" fill="none" stroke="#fff" stroke-width="5" stroke-linecap="round" />
              <path d="M32 12l11 17H21z" fill="#fff" />
              <circle cx="32" cy="47" r="3.5" fill="#fff" />
            </svg>
          </span>
          <span class="brand-text">
            <strong>云帆版本站</strong>
            <small>软件版本管理与依赖分发平台</small>
          </span>
        </router-link>

        <nav class="main-nav" :class="{ open: mobileOpen }" @click="mobileOpen = false">
          <router-link to="/" class="nav-link">首页</router-link>
          <router-link to="/softwares" class="nav-link">软件版本</router-link>
          <router-link to="/dependencies" class="nav-link">依赖库</router-link>
          <router-link v-if="auth.isLoggedIn" to="/instances" class="nav-link">我的实例</router-link>
        </nav>

        <div class="header-right">
          <template v-if="auth.isLoggedIn && auth.user">
            <el-dropdown trigger="click">
              <span class="user-chip">
                <span class="avatar">{{ (auth.user.nickname || auth.user.username).slice(0, 1).toUpperCase() }}</span>
                <span class="username">{{ auth.user.nickname || auth.user.username }}</span>
                <el-icon><ArrowDown /></el-icon>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="router.push('/profile')">个人中心</el-dropdown-item>
                  <el-dropdown-item v-if="auth.canAccessAdmin" @click="router.push('/admin/dashboard')">管理后台</el-dropdown-item>
                  <el-dropdown-item divided @click="handleLogout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button text @click="router.push('/login')">登录</el-button>
            <el-button type="primary" round @click="router.push('/register')">注册</el-button>
          </template>
          <button class="menu-toggle" aria-label="打开菜单" @click="mobileOpen = !mobileOpen">
            <el-icon :size="22"><Menu /></el-icon>
          </button>
        </div>
      </div>
    </header>

    <main class="app-main">
      <router-view />
    </main>

    <footer class="app-footer">
      <div class="footer-inner">
        <span>云帆版本站 · 小学期课程项目</span>
        <span>Spring Boot 3 · Vue 3 · 纯网页版本管理与依赖分发</span>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100%;
  display: flex;
  flex-direction: column;
}
.app-header {
  position: sticky;
  top: 0;
  z-index: 50;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--vp-border);
}
.header-inner {
  width: min(1200px, calc(100% - 48px));
  height: 68px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  gap: 36px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}
.brand-mark {
  display: inline-flex;
  width: 34px;
  height: 34px;
}
.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}
.brand-text strong {
  font-size: 17px;
  letter-spacing: 1px;
}
.brand-text small {
  font-size: 11px;
  color: var(--vp-muted);
  margin-top: 2px;
}
.main-nav {
  display: flex;
  gap: 8px;
  flex: 1;
}
.nav-link {
  padding: 8px 14px;
  border-radius: 9px;
  font-size: 14.5px;
  color: #33445e;
  font-weight: 500;
  transition: all 0.18s ease;
}
.nav-link:hover {
  background: #eef4ff;
  color: var(--vp-primary);
}
.nav-link.router-link-exact-active {
  background: #eaf2ff;
  color: var(--vp-primary);
  font-weight: 600;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  padding: 4px 8px 4px 4px;
  border-radius: 999px;
  color: #24344d;
  outline: none;
}
.user-chip:hover {
  background: #f1f5fb;
}
.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
  color: #fff;
  font-weight: 700;
  font-size: 14px;
}
.username {
  font-size: 14px;
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.menu-toggle {
  display: none;
  border: none;
  background: transparent;
  color: #24344d;
  cursor: pointer;
  padding: 6px;
}
.app-main {
  flex: 1;
}
.app-footer {
  border-top: 1px solid var(--vp-border);
  background: #fff;
  color: var(--vp-muted);
  font-size: 12.5px;
}
.footer-inner {
  width: min(1200px, calc(100% - 48px));
  margin: 0 auto;
  min-height: 58px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 0;
}
@media (max-width: 860px) {
  .header-inner {
    width: calc(100% - 28px);
    gap: 12px;
  }
  .brand-text small {
    display: none;
  }
  .menu-toggle {
    display: inline-flex;
  }
  .main-nav {
    display: none;
    position: absolute;
    left: 0;
    right: 0;
    top: 68px;
    flex-direction: column;
    background: #fff;
    padding: 12px 20px 16px;
    border-bottom: 1px solid var(--vp-border);
    box-shadow: 0 12px 24px rgba(16, 33, 58, 0.08);
  }
  .main-nav.open {
    display: flex;
  }
  .header-right {
    margin-left: auto;
  }
  .username {
    display: none;
  }
}
</style>

