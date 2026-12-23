<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', nickname: '', email: '', password: '', confirmPassword: '' })

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{3,32}$/, message: '3-32 位字母、数字或下划线', trigger: 'blur' }
  ],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (value !== form.password) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await auth.register({
      username: form.username,
      password: form.password,
      nickname: form.nickname || undefined,
      email: form.email || undefined
    })
    ElMessage.success('注册成功，请使用新账号登录')
    router.push({ path: '/login', query: { username: form.username } })
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="register-page">
    <div class="register-card">
      <router-link to="/" class="brand-link">
        <el-icon><Back /></el-icon> 返回首页
      </router-link>
      <h2>注册新账号</h2>
      <p class="muted">注册后默认获得「普通用户」角色，可创建并管理自己的实例。</p>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="3-32 位字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="选填，最多 64 个字符" maxlength="64" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="选填" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="6-64 位" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password placeholder="再次输入密码" />
        </el-form-item>
        <el-button type="primary" class="submit-btn" :loading="loading" @click="submit">注 册</el-button>
      </el-form>
      <div class="switch-line">已有账号？<router-link to="/login">直接登录</router-link></div>
    </div>
  </div>
</template>

<style scoped>
.register-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 16px;
  background:
    radial-gradient(800px 420px at 15% 10%, rgba(31, 111, 235, 0.13), transparent 65%),
    radial-gradient(720px 400px at 90% 90%, rgba(19, 184, 166, 0.15), transparent 65%),
    var(--vp-bg);
}
.register-card {
  width: 100%;
  max-width: 470px;
  background: #fff;
  border: 1px solid var(--vp-border);
  border-radius: 18px;
  box-shadow: 0 24px 60px rgba(16, 33, 58, 0.1);
  padding: 30px 34px 28px;
}
.brand-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--vp-muted);
  font-size: 13px;
  margin-bottom: 16px;
}
.brand-link:hover {
  color: var(--vp-primary);
}
.register-card h2 {
  margin: 0 0 6px;
  font-size: 24px;
}
.register-card > .muted {
  margin: 0 0 20px;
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
  margin-top: 18px;
}
.switch-line a {
  color: var(--vp-primary);
  font-weight: 600;
  margin-left: 4px;
}
</style>

