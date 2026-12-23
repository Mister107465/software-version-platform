<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import { ROLE_LABELS, type PageResult, type RoleVO, type UserVO } from '@/types'
import { formatDate } from '@/utils/format'

const loading = ref(false)
const users = ref<UserVO[]>([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', status: '' })
const roles = ref<RoleVO[]>([])
const roleDialog = reactive({ visible: false, user: null as UserVO | null, roleIds: [] as number[], saving: false })

async function loadUsers() {
  loading.value = true
  try {
    const data = await api.get<PageResult<UserVO>>('/admin/users', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status || undefined
      }
    })
    users.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  try {
    roles.value = await api.get<RoleVO[]>('/admin/roles', { silent: true })
  } catch {
    roles.value = []
  }
}

function search() {
  query.pageNum = 1
  loadUsers()
}

function reset() {
  query.keyword = ''
  query.status = ''
  query.pageNum = 1
  loadUsers()
}

async function toggleStatus(user: UserVO) {
  const next = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try {
    await ElMessageBox.confirm(
      next === 'DISABLED' ? `停用后「${user.username}」将无法登录，确定继续？` : `确定重新启用「${user.username}」吗？`,
      next === 'DISABLED' ? '停用用户' : '启用用户',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await api.patch(`/admin/users/${user.id}/status`, { status: next })
  ElMessage.success(next === 'DISABLED' ? '用户已停用' : '用户已启用')
  loadUsers()
}

function openRoleDialog(user: UserVO) {
  roleDialog.user = user
  roleDialog.roleIds = roles.value.filter((r) => user.roles.includes(r.code)).map((r) => r.id)
  roleDialog.visible = true
}

async function saveRoles() {
  if (!roleDialog.user) return
  if (roleDialog.roleIds.length === 0) {
    ElMessage.warning('至少选择一个角色')
    return
  }
  roleDialog.saving = true
  try {
    await api.put(`/admin/users/${roleDialog.user.id}/roles`, { roleIds: roleDialog.roleIds })
    ElMessage.success('角色已更新')
    roleDialog.visible = false
    loadUsers()
  } finally {
    roleDialog.saving = false
  }
}

onMounted(() => {
  loadUsers()
  loadRoles()
})
</script>

<template>
  <div>
    <div class="vp-card panel">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="搜索用户名 / 昵称 / 邮箱" clearable style="width: 240px" @keyup.enter="search" />
        <el-select v-model="query.status" placeholder="账号状态" clearable style="width: 140px">
          <el-option label="正常" value="ACTIVE" />
          <el-option label="已停用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon> 查询</el-button>
        <el-button @click="reset">重置</el-button>
        <div class="spacer"></div>
        <span class="muted" style="font-size: 13px">共 {{ total }} 位用户</span>
      </div>
      <el-table v-loading="loading" :data="users" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" min-width="130">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="mini-avatar">{{ (row.nickname || row.username).slice(0, 1).toUpperCase() }}</span>
              <span>{{ row.username }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="nickname" label="昵称" min-width="120" />
        <el-table-column prop="email" label="邮箱" min-width="170">
          <template #default="{ row }">{{ row.email || '-' }}</template>
        </el-table-column>
        <el-table-column label="角色" min-width="190">
          <template #default="{ row }">
            <el-tag v-for="r in row.roles" :key="r" size="small" effect="plain" style="margin-right: 6px">
              {{ ROLE_LABELS[r] || r }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
              {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="170">
          <template #default="{ row }">{{ formatDate(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openRoleDialog(row)">分配角色</el-button>
            <el-button link :type="row.status === 'ACTIVE' ? 'danger' : 'success'" @click="toggleStatus(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total"
                       v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
                       :page-sizes="[10, 20, 50]" @current-change="loadUsers" @size-change="search" />
      </div>
    </div>

    <el-dialog v-model="roleDialog.visible" title="分配角色" width="460px">
      <div v-if="roleDialog.user" class="role-dialog-tip">
        用户：<b>{{ roleDialog.user.nickname || roleDialog.user.username }}</b>（{{ roleDialog.user.username }}）
      </div>
      <el-checkbox-group v-model="roleDialog.roleIds" class="role-checks">
        <el-checkbox v-for="r in roles" :key="r.id" :value="r.id" border>
          {{ r.name }}<span class="muted" style="font-size: 12px; margin-left: 6px">{{ r.code }}</span>
        </el-checkbox>
      </el-checkbox-group>
      <div v-if="roles.length === 0" class="muted" style="font-size: 13px">暂无可用角色列表（需要角色管理查看权限）</div>
      <template #footer>
        <el-button @click="roleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="roleDialog.saving" @click="saveRoles">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.panel {
  padding: 20px 22px;
}
.user-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.mini-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
.role-dialog-tip {
  margin-bottom: 16px;
  font-size: 13.5px;
  color: #445672;
}
.role-checks {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.role-checks .el-checkbox {
  margin-right: 0;
  height: 42px;
}
</style>

