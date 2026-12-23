<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import type { DistSource } from '@/types'
import { formatDate } from '@/utils/format'

const loading = ref(false)
const list = ref<DistSource[]>([])
const dialog = reactive({ visible: false, editing: null as DistSource | null, saving: false })
const form = reactive({ name: '', type: 'LOCAL', baseUrl: '', bucket: '', priority: 100, status: 'ENABLED' })
const checkingId = ref<number | null>(null)

const typeOptions = [
  { value: 'LOCAL', label: 'LOCAL · 本地/主存储直连' },
  { value: 'HTTP', label: 'HTTP · 备用镜像' },
  { value: 'MINIO', label: 'MINIO · 对象存储' },
  { value: 'NGINX', label: 'NGINX · 反向代理' },
  { value: 'CDN', label: 'CDN · 内容加速（扩展）' }
]

async function load() {
  loading.value = true
  try {
    list.value = await api.get<DistSource[]>('/admin/sources')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.editing = null
  Object.assign(form, { name: '', type: 'LOCAL', baseUrl: '', bucket: '', priority: 100, status: 'ENABLED' })
  dialog.visible = true
}

function openEdit(row: DistSource) {
  dialog.editing = row
  Object.assign(form, {
    name: row.name, type: row.type, baseUrl: row.baseUrl || '', bucket: row.bucket || '',
    priority: row.priority, status: row.status
  })
  dialog.visible = true
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('请填写分发源名称')
    return
  }
  if (form.type !== 'LOCAL' && !form.baseUrl.trim()) {
    ElMessage.warning('非本地类型需要填写访问地址')
    return
  }
  dialog.saving = true
  try {
    const payload = { ...form, name: form.name.trim(), baseUrl: form.baseUrl.trim() || null, bucket: form.bucket.trim() || null }
    if (dialog.editing) {
      await api.put(`/admin/sources/${dialog.editing.id}`, payload)
      ElMessage.success('分发源已更新')
    } else {
      await api.post('/admin/sources', payload)
      ElMessage.success('分发源已创建')
    }
    dialog.visible = false
    await load()
  } finally {
    dialog.saving = false
  }
}

async function remove(row: DistSource) {
  try {
    await ElMessageBox.confirm(`确定删除分发源「${row.name}」吗？`, '删除分发源', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/admin/sources/${row.id}`)
  ElMessage.success('分发源已删除')
  await load()
}

async function check(row: DistSource) {
  checkingId.value = row.id
  try {
    const updated = await api.post<DistSource>(`/admin/sources/${row.id}/check`)
    if (updated.lastHealthOk === 1) ElMessage.success(`「${updated.name}」健康检查通过`)
    else ElMessage.warning(`「${updated.name}」当前不可达（离线或为示例地址）`)
    await load()
  } finally {
    checkingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="vp-card info-banner">
      <div class="banner-icon"><el-icon :size="22"><Connection /></el-icon></div>
      <div>
        <b>分发源与镜像</b>
        <p>下载票据会按优先级返回已启用的分发源，并优先使用排在最前的可用源。开发/演示环境使用本地存储，生产环境可切换 MinIO 或接入 CDN。</p>
      </div>
      <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建分发源</el-button>
    </div>
    <div class="vp-card panel">
      <el-table v-loading="loading" :data="list" stripe>
        <el-table-column label="优先级" width="86" align="center">
          <template #default="{ row }"><span class="priority">{{ row.priority }}</span></template>
        </el-table-column>
        <el-table-column label="名称" min-width="200">
          <template #default="{ row }">
            <b>{{ row.name }}</b>
            <div v-if="row.bucket" class="muted mono" style="font-size: 11.5px">bucket: {{ row.bucket }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="{ row }"><el-tag size="small" effect="plain" round>{{ row.type }}</el-tag></template>
        </el-table-column>
        <el-table-column label="访问地址" min-width="230">
          <template #default="{ row }"><span class="mono">{{ row.baseUrl || '-' }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '已启用' : '已停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近健康检查" min-width="200">
          <template #default="{ row }">
            <template v-if="row.lastHealthAt">
              <el-tag :type="row.lastHealthOk === 1 ? 'success' : 'danger'" size="small" effect="light">
                {{ row.lastHealthOk === 1 ? '可用' : '不可用' }}
              </el-tag>
              <span class="muted" style="font-size: 12px; margin-left: 6px">{{ formatDate(row.lastHealthAt) }}</span>
            </template>
            <span v-else class="muted">尚未检查</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :loading="checkingId === row.id" @click="check(row)">健康检查</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && list.length === 0" class="empty-box">暂无分发源，点击右上角新建</div>
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑分发源' : '新建分发源'" width="560px">
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="form.name" maxlength="128" placeholder="如 平台主站直连 / 华东镜像" />
        </el-form-item>
        <div class="two-col">
          <el-form-item label="类型">
            <el-select v-model="form.type" style="width: 100%">
              <el-option v-for="t in typeOptions" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="优先级（数字越小越优先）">
            <el-input-number v-model="form.priority" :min="1" :max="9999" style="width: 100%" />
          </el-form-item>
        </div>
        <el-form-item label="访问地址">
          <el-input v-model="form.baseUrl" maxlength="512" placeholder="如 https://mirror.example.com/files（LOCAL 可留空）" />
        </el-form-item>
        <div class="two-col">
          <el-form-item label="存储桶（选填）">
            <el-input v-model="form.bucket" maxlength="128" placeholder="如 version-platform" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="启用（参与下载票据）" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.info-banner {
  padding: 18px 22px; display: flex; align-items: center; gap: 14px; margin-bottom: 18px;
  background: radial-gradient(420px 180px at 96% 0%, rgba(31, 111, 235, 0.1), transparent 70%), #fff;
}
.banner-icon { width: 44px; height: 44px; border-radius: 13px; flex-shrink: 0; background: #eaf2ff; color: var(--vp-primary); display: flex; align-items: center; justify-content: center; }
.info-banner b { font-size: 15px; }
.info-banner p { margin: 4px 0 0; color: #60738d; font-size: 12.8px; line-height: 1.7; flex: 1; }
.panel { padding: 20px 22px; }
.priority { display: inline-flex; align-items: center; justify-content: center; width: 30px; height: 30px; border-radius: 50%; background: #eef4ff; color: var(--vp-primary); font-weight: 700; font-size: 13px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
@media (max-width: 600px) { .two-col { grid-template-columns: 1fr; } }
</style>
