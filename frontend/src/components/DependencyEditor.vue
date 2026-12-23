<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import type { DepPackage, DepPackageDetail, DepVersion, RelationRow } from '@/types'

const props = defineProps<{
  modelValue: RelationRow[]
  excludePackageId?: number
  disabled?: boolean
}>()
const emit = defineEmits<{ (e: 'update:modelValue', value: RelationRow[]): void }>()

const packages = ref<DepPackage[]>([])
const versionsMap = reactive<Record<number, DepVersion[]>>({})
const form = reactive<{
  targetPackageId: number | undefined
  targetVersionId: number | undefined
  versionRange: string
  required: boolean
}>({ targetPackageId: undefined, targetVersionId: undefined, versionRange: '', required: true })
const loadingVersions = ref(false)

async function loadPackages() {
  try {
    const data = await api.get<{ records: DepPackage[] }>('/admin/dep-packages', { params: { pageSize: 100 } })
    packages.value = data.records.filter((p) => p.status === 'ACTIVE')
  } catch {
    packages.value = []
  }
}

async function onPackageChange(packageId: number | undefined) {
  form.targetVersionId = undefined
  if (!packageId) return
  if (!versionsMap[packageId]) {
    loadingVersions.value = true
    try {
      const detail = await api.get<DepPackageDetail>(`/admin/dep-packages/${packageId}`)
      versionsMap[packageId] = detail.versions.filter((v) => ['RELEASED', 'DEPRECATED'].includes(v.status))
    } catch {
      versionsMap[packageId] = []
    } finally {
      loadingVersions.value = false
    }
  }
}

function labelOf(pkg: DepPackage) {
  return `${pkg.namespace}:${pkg.name}${pkg.displayName ? ' · ' + pkg.displayName : ''}`
}

function addRow() {
  if (!form.targetPackageId) {
    ElMessage.warning('请先选择依赖包')
    return
  }
  const pkg = packages.value.find((p) => p.id === form.targetPackageId)
  if (!pkg) return
  if (props.modelValue.some((r) => r.targetPackageId === form.targetPackageId)) {
    ElMessage.warning('同一个依赖包只能声明一条约束，请先删除旧行或合并版本范围')
    return
  }
  if (!form.targetVersionId && !form.versionRange.trim()) {
    ElMessage.warning('请指定具体版本或填写版本范围')
    return
  }
  let targetVersionLabel: string | undefined
  if (form.targetVersionId) {
    const dv = (versionsMap[form.targetPackageId] || []).find((v) => v.id === form.targetVersionId)
    targetVersionLabel = dv ? dv.version : undefined
  }
  const row: RelationRow = {
    targetPackageId: form.targetPackageId,
    targetVersionId: form.targetVersionId || null,
    versionRange: form.targetVersionId ? (form.versionRange.trim() || null) : form.versionRange.trim(),
    required: form.required,
    packageLabel: `${pkg.namespace}:${pkg.name}`,
    targetVersionLabel
  }
  emit('update:modelValue', [...props.modelValue, row])
  form.targetPackageId = undefined
  form.targetVersionId = undefined
  form.versionRange = ''
  form.required = true
}

function removeRow(index: number) {
  const next = props.modelValue.slice()
  next.splice(index, 1)
  emit('update:modelValue', next)
}

onMounted(loadPackages)
</script>

<template>
  <div>
    <el-table :data="modelValue" empty-text="暂未声明依赖" size="default">
      <el-table-column label="依赖包" min-width="220">
        <template #default="{ row }">
          <span class="mono strong">{{ row.packageLabel || ('#' + row.targetPackageId) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="版本约束" min-width="180">
        <template #default="{ row }">
          <span v-if="row.targetVersionId" class="mono">指定 v{{ row.targetVersionLabel || ('#' + row.targetVersionId) }}</span>
          <span v-else class="mono range-chip">{{ row.versionRange }}</span>
          <span v-if="row.targetVersionId && row.versionRange" class="mono muted"> 且 {{ row.versionRange }}</span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="86" align="center">
        <template #default="{ row }">
          <el-tag :type="row.required ? 'danger' : 'info'" size="small" effect="light" round>{{ row.required ? '必选' : '可选' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="!disabled" label="操作" width="76" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="removeRow($index)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!disabled" class="add-box">
      <div class="add-title"><el-icon><Plus /></el-icon> 添加依赖声明</div>
      <div class="add-row">
        <el-select v-model="form.targetPackageId" filterable placeholder="选择依赖包（坐标）" style="flex: 1.4; min-width: 220px"
                   @change="onPackageChange">
          <el-option v-for="p in packages" :key="p.id" :label="labelOf(p)" :value="p.id"
                     :disabled="p.id === excludePackageId" />
        </el-select>
        <el-select v-model="form.targetVersionId" clearable filterable placeholder="不指定（按范围解析）" style="flex: 1; min-width: 180px"
                   :loading="loadingVersions" :disabled="!form.targetPackageId">
          <el-option v-for="v in (form.targetPackageId ? versionsMap[form.targetPackageId] || [] : [])" :key="v.id"
                     :label="`v${v.version}${v.status === 'DEPRECATED' ? '（已弃用）' : ''}`" :value="v.id" />
        </el-select>
        <el-input v-model="form.versionRange" placeholder="版本范围，如 ^1.2.0 或 >=1.2.0 <2.0.0" clearable style="flex: 1.2; min-width: 200px" />
        <div class="req-switch">
          <span>必选</span>
          <el-switch v-model="form.required" />
        </div>
        <el-button type="primary" plain @click="addRow">添加</el-button>
      </div>
      <div class="add-tip">
        约束写法：精确 <code>1.2.3</code>、兼容 <code>^1.2.3</code>、近似 <code>~1.2.3</code>、比较 <code>&gt;=1.2.0 &lt;2.0.0</code>、通配 <code>1.2.*</code>。
        指定具体版本时以指定版本为准；可选依赖仅作安装建议，不会被自动解析。
      </div>
    </div>
  </div>
</template>

<style scoped>
.strong { font-weight: 700; color: #1b3352; }
.range-chip {
  background: #eef4ff;
  color: #2654a8;
  border-radius: 6px;
  padding: 3px 8px;
}
.add-box {
  margin-top: 16px;
  border: 1px dashed #c9d8ec;
  border-radius: 12px;
  padding: 14px 16px;
  background: #f9fbfe;
}
.add-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  font-weight: 600;
  color: #2c4464;
  margin-bottom: 11px;
}
.add-row {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
  align-items: center;
}
.req-switch {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #445672;
}
.add-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #7a8da6;
  line-height: 1.7;
}
.add-tip code {
  background: #eef3fa;
  padding: 1px 5px;
  border-radius: 4px;
  font-family: "Cascadia Code", Consolas, monospace;
}
</style>
