<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { ROLE_LABELS } from '@/types'

const auth = useAuthStore()
const router = useRouter()
const roleLabels = computed(() => (auth.user?.roles || []).map((r) => ROLE_LABELS[r] || r).join('、'))

const quickLinks = [
  { title: '软件与版本', desc: '创建软件条目与版本草稿，上传制品并提交审核', path: '/admin/softwares', perm: 'version:write', icon: 'Box' },
  { title: '审核工作台', desc: '审核待发布的版本，通过、驳回或发布', path: '/admin/reviews', perm: 'version:review', icon: 'Stamp' },
  { title: '依赖管理', desc: '维护依赖包、版本、文件与传递依赖关系', path: '/admin/dependencies', perm: 'dep:write', icon: 'Files' },
  { title: '用户管理', desc: '查询用户、启停账号、分配角色', path: '/admin/users', perm: 'user:manage', icon: 'User' },
  { title: '角色权限', desc: '维护角色与权限点，控制后台功能访问', path: '/admin/roles', perm: 'role:manage', icon: 'Key' },
  { title: '审计日志', desc: '查看登录、发布、权限变更等关键操作记录', path: '/admin/audit', perm: 'audit:read', icon: 'Document' }
]
const visibleLinks = computed(() => quickLinks.filter((l) => auth.has(l.perm)))
</script>

<template>
  <div>
    <div class="hello vp-card">
      <div>
        <div class="hello-title">你好，{{ auth.user?.nickname || auth.user?.username }}</div>
        <p>当前身份：{{ roleLabels }}。欢迎使用云帆版本站管理后台。</p>
      </div>
      <div class="hello-icon"><el-icon :size="40"><DataBoard /></el-icon></div>
    </div>
    <h3 class="section-title">快捷入口</h3>
    <div class="quick-grid">
      <div v-for="l in visibleLinks" :key="l.path" class="vp-card quick-card" @click="router.push(l.path)">
        <div class="quick-icon"><el-icon :size="22"><component :is="l.icon" /></el-icon></div>
        <div>
          <h4>{{ l.title }}</h4>
          <p>{{ l.desc }}</p>
        </div>
        <el-icon class="quick-arrow"><ArrowRight /></el-icon>
      </div>
    </div>
  </div>
</template>

<style scoped>
.hello {
  padding: 26px 28px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  background:
    radial-gradient(420px 180px at 95% 10%, rgba(19, 184, 166, 0.16), transparent 70%),
    #fff;
  margin-bottom: 26px;
}
.hello-title {
  font-size: 21px;
  font-weight: 700;
  margin-bottom: 6px;
}
.hello p {
  margin: 0;
  color: var(--vp-muted);
  font-size: 13.5px;
}
.hello-icon {
  width: 66px;
  height: 66px;
  border-radius: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #1f6feb;
  background: #eaf2ff;
}
.section-title {
  font-size: 15px;
  margin: 0 0 14px;
  color: #33445e;
}
.quick-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 16px;
}
.quick-card {
  padding: 20px;
  display: flex;
  align-items: center;
  gap: 14px;
  cursor: pointer;
  transition: all 0.18s ease;
}
.quick-card:hover {
  transform: translateY(-3px);
  border-color: #c7dbff;
  box-shadow: 0 16px 34px rgba(16, 33, 58, 0.09);
}
.quick-icon {
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #0e9f8e;
  background: #e4f8f5;
}
.quick-card h4 {
  margin: 0 0 4px;
  font-size: 15px;
}
.quick-card p {
  margin: 0;
  color: var(--vp-muted);
  font-size: 12.5px;
  line-height: 1.6;
}
.quick-arrow {
  margin-left: auto;
  color: #b4c2d6;
}
</style>

