<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const demoAccounts = [
  { role: '管理员', username: 'admin', password: 'Admin@123456' },
  { role: '发布者', username: 'publisher', password: 'Publisher@123' },
  { role: '审核员', username: 'reviewer', password: 'Reviewer@123' },
  { role: '普通用户', username: 'user', password: 'User@123456' }
]

function fillDemo(account: { username: string; password: string }) {
  form.username = account.username
  form.password = account.password
}

onMounted(() => {
  if (typeof route.query.username === 'string') {
    form.username = route.query.username
  }
})

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await auth.login(form.username, form.password)
    ElMessage.success(`欢迎回来，${auth.user?.nickname || auth.user?.username}`)
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
      ? route.query.redirect
      : (auth.canAccessAdmin ? '/admin/dashboard' : '/')
    router.push(redirect)
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-panel">
      <router-link to="/" class="back-home"><el-icon><Back /></el-icon> 返回首页</router-link>
      <div class="panel-copy">
        <div class="panel-logo">
          <svg viewBox="0 0 64 64" width="46" height="46" aria-hidden="true">
            <rect width="64" height="64" rx="15" fill="rgba(255,255,255,0.16)" />
            <path d="M14 40c7-7 12-7 18 0s11 7 18 0" fill="none" stroke="#fff" stroke-width="5" stroke-linecap="round" />
            <path d="M32 12l11 17H21z" fill="#fff" />
            <circle cx="32" cy="47" r="3.5" fill="#fff" />
          </svg>
        </div>
        <h1>云帆版本站</h1>
        <p>软件版本管理与依赖分发平台<br />让每一次发布都有迹可循，让每一份依赖都可验证。</p>
        <ul class="feature-list">
          <li><el-icon><CircleCheck /></el-icon> 版本审核发布状态机</li>
          <li><el-icon><CircleCheck /></el-icon> 语义化依赖解析与冲突检测</li>
          <li><el-icon><CircleCheck /></el-icon> 实例启动预检与日志诊断</li>
        </ul>
      </div>
      <div class="panel-foot">小学期课程项目 · Spring Boot 3 + Vue 3</div>
    </div>

    <div class="auth-main">
      <div class="login-card">
        <h2>欢迎登录</h2>
        <p class="muted">使用你的平台账号继续</p>
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="请输入用户名" :prefix-icon="'User'" autocomplete="username" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" show-password placeholder="请输入密码"
                      :prefix-icon="'Lock'" autocomplete="current-password" />
          </el-form-item>
          <el-button type="primary" class="submit-btn" :loading="loading" @click="submit">登 录</el-button>
        </el-form>
        <div class="switch-line">
          还没有账号？<router-link to="/register">立即注册</router-link>
        </div>
        <div class="demo-box">
          <div class="demo-title">演示账号（点击填入）</div>
          <div class="demo-grid">
            <button v-for="a in demoAccounts" :key="a.username" type="button" class="demo-chip" @click="fillDemo(a)">
              <b>{{ a.role }}</b><span>{{ a.username }}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: flex;
  background: var(--vp-bg);
}
.auth-panel {
  width: 44%;
  max-width: 560px;
  min-height: 100vh;
  padding: 36px 48px;
  color: #fff;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(600px 360px at 85% 15%, rgba(19, 184, 166, 0.42), transparent 65%),
    radial-gradient(520px 380px at 0% 90%, rgba(65, 140, 255, 0.4), transparent 65%),
    linear-gradient(150deg, #0c1c33 0%, #12305a 60%, #0f4360 100%);
}
.back-home {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #b7cbe8;
  font-size: 13.5px;
  align-self: flex-start;
}
.back-home:hover {
  color: #fff;
}
.panel-copy {
  margin: auto 0;
}
.panel-logo {
  margin-bottom: 22px;
}
.panel-copy h1 {
  font-size: 38px;
  letter-spacing: 3px;
  margin: 0 0 14px;
}
.panel-copy p {
  font-size: 15px;
  line-height: 1.9;
  color: #c3d5ee;
  margin: 0 0 30px;
}
.feature-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: grid;
  gap: 13px;
}
.feature-list li {
  display: flex;
  align-items: center;
  gap: 9px;
  color: #dbe9fb;
  font-size: 14px;
}
.feature-list .el-icon {
  color: #4fe0c8;
  font-size: 17px;
}
.panel-foot {
  color: #88a4ca;
  font-size: 12px;
  letter-spacing: 0.4px;
}
.auth-main {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 30px 24px;
}
.login-card {
  width: 100%;
  max-width: 420px;
  background: #fff;
  border: 1px solid var(--vp-border);
  border-radius: 18px;
  box-shadow: 0 24px 60px rgba(16, 33, 58, 0.1);
  padding: 36px 34px 30px;
}
.login-card h2 {
  margin: 0 0 6px;
  font-size: 24px;
}
.login-card > .muted {
  margin: 0 0 24px;
  font-size: 13.5px;
}
.submit-btn {
  width: 100%;
  height: 44px;
  font-weight: 600;
  letter-spacing: 2px;
  margin-top: 4px;
}
.switch-line {
  text-align: center;
  font-size: 13.5px;
  color: var(--vp-muted);
  margin: 18px 0 20px;
}
.switch-line a {
  color: var(--vp-primary);
  font-weight: 600;
  margin-left: 4px;
}
.demo-box {
  background: #f6f9fd;
  border: 1px dashed #cfdbea;
  border-radius: 12px;
  padding: 12px 12px 10px;
}
.demo-title {
  font-size: 12px;
  color: var(--vp-muted);
  margin-bottom: 9px;
}
.demo-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.demo-chip {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
  padding: 7px 10px;
  border-radius: 8px;
  border: 1px solid #dbe5f1;
  background: #fff;
  cursor: pointer;
  font-family: inherit;
  color: #33445e;
  font-size: 12px;
  transition: all 0.16s ease;
}
.demo-chip:hover {
  border-color: var(--vp-primary);
  color: var(--vp-primary);
}
.demo-chip b {
  font-weight: 600;
}
.demo-chip span {
  color: #8295ad;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 11.5px;
}
@media (max-width: 900px) {
  .auth-panel {
    display: none;
  }
}
</style>
