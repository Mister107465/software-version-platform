<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { ROLE_LABELS, type UserVO } from '@/types'
import { formatDate } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const profileForm = reactive({ nickname: auth.user?.nickname || '', email: auth.user?.email || '', avatar: auth.user?.avatar || '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const savingProfile = ref(false)
const savingPassword = ref(false)
const passwordRef = ref<FormInstance>()

const passwordRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_r, value: string, cb) => {
        if (value !== passwordForm.newPassword) cb(new Error('两次输入的新密码不一致'))
        else cb()
      },
      trigger: 'blur'
    }
  ]
}

watch(() => auth.user, (u) => {
  if (u) {
    profileForm.nickname = u.nickname || ''
    profileForm.email = u.email || ''
    profileForm.avatar = u.avatar || ''
  }
})

const roleLabel = computed(() => (auth.user?.roles || []).map((r) => ROLE_LABELS[r] || r).join('、'))

async function saveProfile() {
  savingProfile.value = true
  try {
    const updated = await api.put<UserVO>('/users/me', {
      nickname: profileForm.nickname,
      email: profileForm.email || null,
      avatar: profileForm.avatar || null
    })
    auth.setUser(updated)
    ElMessage.success('个人资料已更新')
  } finally {
    savingProfile.value = false
  }
}

async function changePassword() {
  if (!passwordRef.value) return
  const valid = await passwordRef.value.validate().catch(() => false)
  if (!valid) return
  savingPassword.value = true
  try {
    await api.put('/users/me/password', {
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    ElMessage.success('密码已修改，请重新登录')
    await auth.logout()
    router.push('/login')
  } finally {
    savingPassword.value = false
  }
}
</script>

<template>
  <div class="page-container">
    <h1 class="page-title">个人中心</h1>
    <p class="page-subtitle">管理你的账号资料与登录密码。</p>
    <div class="profile-grid">
      <div class="vp-card profile-side">
        <div class="big-avatar">{{ (auth.user?.nickname || auth.user?.username || '?').slice(0, 1).toUpperCase() }}</div>
        <h3>{{ auth.user?.nickname || auth.user?.username }}</h3>
        <div class="username">@{{ auth.user?.username }}</div>
        <el-tag type="primary" effect="light" round>{{ roleLabel || '普通用户' }}</el-tag>
        <div class="meta-list">
          <div><span>账号状态</span><b>{{ auth.user?.status === 'ACTIVE' ? '正常' : '已停用' }}</b></div>
          <div><span>注册时间</span><b>{{ formatDate(auth.user?.createdAt) }}</b></div>
          <div><span>最近登录</span><b>{{ formatDate(auth.user?.lastLoginAt) }}</b></div>
        </div>
        <div v-if="auth.canAccessAdmin" class="admin-entry">
          <el-button type="primary" plain round style="width: 100%" @click="router.push('/admin/dashboard')">进入管理后台</el-button>
        </div>
      </div>

      <div class="profile-main">
        <el-card shadow="never" class="vp-card form-card">
          <template #header><b>基本资料</b></template>
          <el-form :model="profileForm" label-position="top" style="max-width: 520px">
            <el-form-item label="用户名">
              <el-input :model-value="auth.user?.username" disabled />
            </el-form-item>
            <el-form-item label="昵称">
              <el-input v-model="profileForm.nickname" maxlength="64" placeholder="展示给其他人的名字" />
            </el-form-item>
            <el-form-item label="邮箱">
              <el-input v-model="profileForm.email" placeholder="选填" />
            </el-form-item>
            <el-form-item label="头像地址">
              <el-input v-model="profileForm.avatar" placeholder="选填：https://... 图片地址" />
            </el-form-item>
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
          </el-form>
        </el-card>

        <el-card shadow="never" class="vp-card form-card">
          <template #header><b>修改密码</b><span class="muted" style="font-size: 12px; margin-left: 10px">修改后所有会话将退出登录</span></template>
          <el-form ref="passwordRef" :model="passwordForm" :rules="passwordRules" label-position="top" style="max-width: 520px">
            <el-form-item label="原密码" prop="oldPassword">
              <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
            </el-form-item>
            <el-form-item label="新密码" prop="newPassword">
              <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="6-64 位" />
            </el-form-item>
            <el-form-item label="确认新密码" prop="confirmPassword">
              <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="再次输入新密码" />
            </el-form-item>
            <el-button type="warning" plain :loading="savingPassword" @click="changePassword">修改密码</el-button>
          </el-form>
        </el-card>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 290px 1fr;
  gap: 20px;
  align-items: start;
}
.profile-side {
  padding: 28px 24px;
  text-align: center;
  position: sticky;
  top: 90px;
}
.big-avatar {
  width: 82px;
  height: 82px;
  border-radius: 50%;
  margin: 0 auto 14px;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
  color: #fff;
  font-size: 32px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 12px 26px rgba(31, 111, 235, 0.28);
}
.profile-side h3 {
  margin: 0 0 4px;
  font-size: 18px;
}
.profile-side .username {
  color: var(--vp-muted);
  font-size: 13px;
  margin-bottom: 12px;
}
.meta-list {
  margin-top: 22px;
  border-top: 1px dashed var(--vp-border);
  padding-top: 14px;
  display: grid;
  gap: 10px;
}
.meta-list div {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}
.meta-list span {
  color: var(--vp-muted);
}
.meta-list b {
  font-weight: 500;
  color: #33445e;
}
.admin-entry {
  margin-top: 18px;
}
.profile-main {
  display: grid;
  gap: 20px;
}
.form-card {
  border: 1px solid var(--vp-border);
  border-radius: var(--vp-radius);
}
@media (max-width: 820px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
  .profile-side {
    position: static;
  }
}
</style>
