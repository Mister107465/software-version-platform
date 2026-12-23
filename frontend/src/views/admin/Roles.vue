<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import type { PermissionItem, RoleVO } from '@/types'

const loading = ref(false)
const roles = ref<RoleVO[]>([])
const permissions = ref<PermissionItem[]>([])
const dialog = reactive({ visible: false, editing: null as RoleVO | null, saving: false })
const form = reactive({ code: '', name: '', description: '', permissionIds: [] as number[] })

const isAdminBuiltIn = computed(() => dialog.editing?.builtIn === 1 && dialog.editing?.code === 'ADMIN')

function permName(code: string) {
  const p = permissions.value.find((x) => x.code === code)
  return p ? p.name : code
}

async function loadAll() {
  loading.value = true
  try {
    const [r, p] = await Promise.all([
      api.get<RoleVO[]>('/admin/roles'),
      api.get<PermissionItem[]>('/admin/permissions')
    ])
    roles.value = r
    permissions.value = p
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.editing = null
  form.code = ''
  form.name = ''
  form.description = ''
  form.permissionIds = []
  dialog.visible = true
}

function openEdit(role: RoleVO) {
  if (role.builtIn === 1 && role.code === 'ADMIN') {
    ElMessage.info('内置超级管理员角色不可修改')
    return
  }
  dialog.editing = role
  form.code = role.code
  form.name = role.name
  form.description = role.description || ''
  form.permissionIds = [...(role.permissionIds || [])]
  dialog.visible = true
}

async function save() {
  if (!/^[A-Z][A-Z0-9_]{1,31}$/.test(form.code)) {
    ElMessage.warning('角色编码需为 2-32 位大写字母、数字或下划线，且以字母开头')
    return
  }
  if (!form.name.trim()) {
    ElMessage.warning('请填写角色名称')
    return
  }
  dialog.saving = true
  try {
    const payload = { ...form }
    if (dialog.editing) {
      await api.put(`/admin/roles/${dialog.editing.id}`, payload)
      ElMessage.success('角色已更新')
    } else {
      await api.post('/admin/roles', payload)
      ElMessage.success('角色已创建')
    }
    dialog.visible = false
    await loadAll()
  } finally {
    dialog.saving = false
  }
}

onMounted(loadAll)
</script>

<template>
  <div>
    <div class="vp-card panel">
      <div class="toolbar">
        <div>
          <b style="font-size: 15px">角色与权限</b>
          <span class="muted" style="font-size: 12.5px; margin-left: 10px">后端接口与前端按钮均按权限点控制</span>
        </div>
        <div class="spacer"></div>
        <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建角色</el-button>
      </div>
      <el-table v-loading="loading" :data="roles" stripe>
        <el-table-column label="角色" min-width="180">
          <template #default="{ row }">
            <div class="role-title">
              <b>{{ row.name }}</b>
              <el-tag v-if="row.builtIn === 1" size="small" type="info" effect="plain">内置</el-tag>
            </div>
            <div class="mono muted">{{ row.code }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="210">
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column label="权限点" min-width="360">
          <template #default="{ row }">
            <div class="perm-tags">
              <el-tag v-for="code in row.permissionCodes" :key="code" size="small" effect="light" round>
                {{ permName(code) }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="row.builtIn === 1 && row.code === 'ADMIN'" @click="openEdit(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑角色' : '新建角色'" width="620px">
      <el-form label-position="top">
        <div class="two-col">
          <el-form-item label="角色编码">
            <el-input v-model="form.code" :disabled="!!dialog.editing?.builtIn" placeholder="如 AUDITOR" />
          </el-form-item>
          <el-form-item label="角色名称">
            <el-input v-model="form.name" maxlength="64" placeholder="如 审计员" />
          </el-form-item>
        </div>
        <el-form-item label="说明">
          <el-input v-model="form.description" maxlength="255" placeholder="这个角色负责什么" />
        </el-form-item>
        <el-form-item label="权限点">
          <el-checkbox-group v-model="form.permissionIds" class="perm-grid">
            <el-checkbox v-for="p in permissions" :key="p.id" :value="p.id" class="perm-item">
              <span class="perm-name">{{ p.name }}</span>
              <span class="mono muted">{{ p.code }}</span>
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <div v-if="isAdminBuiltIn" class="muted" style="font-size: 12.5px">超级管理员默认拥有全部权限，不可修改。</div>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.panel {
  padding: 20px 22px;
}
.role-title {
  display: flex;
  align-items: center;
  gap: 7px;
}
.perm-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
.perm-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px 14px;
  width: 100%;
}
.perm-item {
  margin-right: 0;
  height: auto;
  padding: 6px 0;
  display: flex;
  align-items: flex-start;
}
.perm-item :deep(.el-checkbox__label) {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.5;
  white-space: normal;
}
.perm-name {
  font-size: 13.5px;
  color: #24344d;
}
.perm-item .mono {
  font-size: 11px;
}
@media (max-width: 640px) {
  .two-col, .perm-grid {
    grid-template-columns: 1fr;
  }
}
</style>

