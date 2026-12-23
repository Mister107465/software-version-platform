<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import type { DepPackage } from '@/types'

interface ConflictVO {
  id: number
  packageAId: number
  coordinateA: string
  packageBId: number
  coordinateB: string
  versionRangeA?: string
  versionRangeB?: string
  level: string
  reason: string
  enabled: boolean
}

const loading = ref(false)
const list = ref<ConflictVO[]>([])
const packages = ref<DepPackage[]>([])
const dialog = reactive({ visible: false, editing: null as ConflictVO | null, saving: false })
const form = reactive({
  packageAId: undefined as number | undefined,
  packageBId: undefined as number | undefined,
  versionRangeA: '',
  versionRangeB: '',
  level: 'ERROR',
  reason: '',
  enabled: true
})

async function load() {
  loading.value = true
  try {
    const [c, p] = await Promise.all([
      api.get<ConflictVO[]>('/admin/dep-conflicts'),
      api.get<{ records: DepPackage[] }>('/admin/dep-packages', { params: { pageSize: 100 } })
    ])
    list.value = c
    packages.value = p.records
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.editing = null
  Object.assign(form, { packageAId: undefined, packageBId: undefined, versionRangeA: '', versionRangeB: '', level: 'ERROR', reason: '', enabled: true })
  dialog.visible = true
}

function openEdit(row: ConflictVO) {
  dialog.editing = row
  Object.assign(form, {
    packageAId: row.packageAId, packageBId: row.packageBId, versionRangeA: row.versionRangeA || '',
    versionRangeB: row.versionRangeB || '', level: row.level, reason: row.reason, enabled: row.enabled
  })
  dialog.visible = true
}

async function save() {
  if (!form.packageAId || !form.packageBId) {
    ElMessage.warning('请选择两个依赖包')
    return
  }
  if (form.packageAId === form.packageBId) {
    ElMessage.warning('不能配置为与自身冲突')
    return
  }
  if (!form.reason.trim()) {
    ElMessage.warning('请填写冲突原因')
    return
  }
  dialog.saving = true
  try {
    const payload = {
      ...form,
      versionRangeA: form.versionRangeA.trim() || null,
      versionRangeB: form.versionRangeB.trim() || null,
      reason: form.reason.trim()
    }
    if (dialog.editing) {
      await api.put(`/admin/dep-conflicts/${dialog.editing.id}`, payload)
      ElMessage.success('不兼容规则已更新')
    } else {
      await api.post('/admin/dep-conflicts', payload)
      ElMessage.success('不兼容规则已创建')
    }
    dialog.visible = false
    await load()
  } finally {
    dialog.saving = false
  }
}

async function remove(row: ConflictVO) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.coordinateA} × ${row.coordinateB}」的不兼容规则吗？`, '删除规则', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/admin/dep-conflicts/${row.id}`)
  ElMessage.success('规则已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="vp-card info-banner">
      <div class="banner-icon"><el-icon :size="22"><WarningFilled /></el-icon></div>
      <div>
        <b>依赖不兼容规则</b>
        <p>当一次解析结果同时选中两个依赖包且版本分别落在配置的范围内时触发。ERROR 会阻止解析和实例变更，WARN 只提示不阻止。版本范围留空或填 <code>*</code> 表示任意版本。</p>
      </div>
      <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建规则</el-button>
    </div>
    <div class="vp-card panel">
      <el-table v-loading="loading" :data="list" stripe empty-text="暂无人工维护的不兼容规则">
        <el-table-column label="依赖包 A" min-width="220">
          <template #default="{ row }">
            <span class="mono coord">{{ row.coordinateA }}</span>
            <div class="range-chip">{{ row.versionRangeA || '任意版本' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="" width="50" align="center">
          <template #default><span class="cross">×</span></template>
        </el-table-column>
        <el-table-column label="依赖包 B" min-width="220">
          <template #default="{ row }">
            <span class="mono coord">{{ row.coordinateB }}</span>
            <div class="range-chip">{{ row.versionRangeB || '任意版本' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="级别" width="92" align="center">
          <template #default="{ row }">
            <el-tag :type="row.level === 'ERROR' ? 'danger' : 'warning'" effect="light" round>{{ row.level === 'ERROR' ? '阻止' : '警告' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="240" />
        <el-table-column label="状态" width="86" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑不兼容规则' : '新建不兼容规则'" width="620px">
      <el-form label-position="top">
        <div class="pair">
          <div>
            <el-form-item label="依赖包 A" required>
              <el-select v-model="form.packageAId" filterable placeholder="选择依赖包" style="width: 100%">
                <el-option v-for="p in packages" :key="p.id" :label="`${p.namespace}:${p.name} · ${p.displayName || ''}`" :value="p.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="A 的条件版本范围（选填）">
              <el-input v-model="form.versionRangeA" placeholder="如 0.5.*，留空表示任意版本" />
            </el-form-item>
          </div>
          <div class="pair-cross">×</div>
          <div>
            <el-form-item label="依赖包 B" required>
              <el-select v-model="form.packageBId" filterable placeholder="选择依赖包" style="width: 100%">
                <el-option v-for="p in packages" :key="p.id" :label="`${p.namespace}:${p.name} · ${p.displayName || ''}`" :value="p.id" :disabled="p.id === form.packageAId" />
              </el-select>
            </el-form-item>
            <el-form-item label="B 的条件版本范围（选填）">
              <el-input v-model="form.versionRangeB" placeholder="如 1.*，留空表示任意版本" />
            </el-form-item>
          </div>
        </div>
        <div class="two-col">
          <el-form-item label="级别">
            <el-radio-group v-model="form.level">
              <el-radio value="ERROR">ERROR · 阻止解析</el-radio>
              <el-radio value="WARN">WARN · 仅提示</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="启用">
            <el-switch v-model="form.enabled" />
          </el-form-item>
        </div>
        <el-form-item label="冲突原因" required>
          <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="说明为什么不兼容、用户应如何处理" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.info-banner { padding: 18px 22px; display: flex; align-items: center; gap: 14px; margin-bottom: 18px; background: radial-gradient(420px 180px at 96% 0%, rgba(214, 69, 107, 0.1), transparent 70%), #fff; }
.banner-icon { width: 44px; height: 44px; border-radius: 13px; flex-shrink: 0; background: #fff0f3; color: #c2355b; display: flex; align-items: center; justify-content: center; }
.info-banner b { font-size: 15px; }
.info-banner p { margin: 4px 0 0; color: #60738d; font-size: 12.8px; line-height: 1.7; flex: 1; }
.info-banner code { background: #eef3fa; padding: 1px 5px; border-radius: 4px; }
.panel { padding: 20px 22px; }
.coord { font-weight: 700; color: #173352; font-size: 13px; }
.range-chip { display: inline-block; margin-top: 5px; background: #eef4ff; color: #2458aa; border-radius: 6px; padding: 2px 8px; font-family: "Cascadia Code", Consolas, monospace; font-size: 11.5px; }
.cross { font-size: 18px; color: #d6456b; font-weight: 700; }
.pair { display: grid; grid-template-columns: 1fr 28px 1fr; gap: 8px; align-items: start; }
.pair-cross { padding-top: 34px; text-align: center; font-size: 18px; color: #d6456b; font-weight: 700; }
.two-col { display: grid; grid-template-columns: 1.4fr 0.6fr; gap: 14px; align-items: center; }
@media (max-width: 640px) { .pair { grid-template-columns: 1fr; } .pair-cross { padding-top: 0; } .two-col { grid-template-columns: 1fr; } }
</style>
