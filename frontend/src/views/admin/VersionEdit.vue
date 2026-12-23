<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type UploadRequestOptions } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DependencyEditor from '@/components/DependencyEditor.vue'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  CHANNEL_LABELS, VERSION_STATUS_LABELS, type RelationRow, type VersionDetail, type VersionFile
} from '@/types'
import { formatBytes, formatDate, shortHash } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const savingDeps = ref(false)
const uploadPrimary = ref(false)
const detail = ref<VersionDetail | null>(null)
const relations = ref<RelationRow[]>([])
const form = reactive({ versionNo: '', channel: 'STABLE', releaseDate: '', releaseNotes: '' })

const editable = computed(() => detail.value?.version.status === 'DRAFT' && auth.has('version:write'))
const canPublish = computed(() => auth.has('version:publish'))
const isDownloadable = computed(() => detail.value && ['RELEASED', 'DEPRECATED'].includes(detail.value.version.status))

async function load() {
  loading.value = true
  try {
    const data = await api.get<VersionDetail>(`/admin/versions/${id.value}`)
    detail.value = data
    Object.assign(form, {
      versionNo: data.version.versionNo,
      channel: data.version.channel,
      releaseDate: data.version.releaseDate || '',
      releaseNotes: data.version.releaseNotes || ''
    })
    relations.value = data.dependencies.map((d) => ({
      targetPackageId: d.targetPackageId,
      targetVersionId: d.targetVersionId || null,
      versionRange: d.versionRange || null,
      required: d.required,
      packageLabel: `${d.namespace}:${d.packageName}`,
      targetVersionLabel: d.targetVersion || undefined
    }))
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

watch(id, load, { immediate: true })

function channelTag(channel: string) {
  return channel === 'STABLE' ? 'success' : channel === 'BETA' ? 'warning' : 'info'
}
function statusTag(status: string) {
  switch (status) {
    case 'RELEASED': return 'success'
    case 'PENDING': return 'warning'
    case 'APPROVED': return 'primary'
    case 'DEPRECATED': return 'warning'
    case 'YANKED': return 'danger'
    default: return 'info'
  }
}

async function saveBasic() {
  if (!/^[0-9]+\.[0-9]+\.[0-9]+([-+][0-9A-Za-z.-]+)?$/.test(form.versionNo.trim())) {
    ElMessage.warning('版本号需为语义化版本，如 1.2.0 或 1.2.0-beta.1')
    return
  }
  saving.value = true
  try {
    await api.put(`/admin/versions/${id.value}`, {
      versionNo: form.versionNo.trim(),
      channel: form.channel,
      releaseDate: form.releaseDate || null,
      releaseNotes: form.releaseNotes || null
    })
    ElMessage.success('版本信息已保存')
    await load()
  } finally {
    saving.value = false
  }
}

async function handleUpload(options: UploadRequestOptions) {
  const file = options.file as File
  if (file.size > 200 * 1024 * 1024) {
    ElMessage.warning('单个文件不能超过 200MB')
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    await api.post(`/admin/versions/${id.value}/files?primary=${uploadPrimary.value}`, fd, { timeout: 120000 })
    ElMessage.success(`文件 ${file.name} 上传成功`)
    uploadPrimary.value = false
    await load()
  } finally {
    uploading.value = false
  }
}

async function deleteFile(file: VersionFile) {
  try {
    await ElMessageBox.confirm(`确定删除文件 ${file.fileName} 吗？存储中的文件也会一并清理。`, '删除文件', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/admin/versions/${id.value}/files/${file.id}`)
  ElMessage.success('文件已删除')
  await load()
}

async function saveDependencies() {
  savingDeps.value = true
  try {
    await api.put(`/admin/versions/${id.value}/dependencies`, relations.value.map((r) => ({
      targetPackageId: r.targetPackageId,
      targetVersionId: r.targetVersionId || null,
      versionRange: r.versionRange || null,
      required: r.required
    })))
    ElMessage.success('依赖声明已保存')
    await load()
  } finally {
    savingDeps.value = false
  }
}
</script>

<template>
  <div v-loading="loading">
    <div class="vp-card head">
      <div class="head-left">
        <el-button circle plain @click="router.push(detail ? `/admin/softwares/${detail.version.softwareId}/versions` : '/admin/softwares')">
          <el-icon><ArrowLeft /></el-icon>
        </el-button>
        <div v-if="detail">
          <div class="head-title">
            {{ detail.software.name }} <span class="ver">v{{ detail.version.versionNo }}</span>
            <el-tag size="small" :type="channelTag(detail.version.channel)" effect="light" round>{{ CHANNEL_LABELS[detail.version.channel] }}</el-tag>
            <el-tag size="small" :type="statusTag(detail.version.status)" effect="light">{{ VERSION_STATUS_LABELS[detail.version.status] || detail.version.status }}</el-tag>
          </div>
          <div class="muted" style="font-size: 12.5px; margin-top: 3px">
            创建于 {{ formatDate(detail.version.createdAt) }} · 最近更新 {{ formatDate(detail.version.updatedAt) }}
            <template v-if="detail.version.publishedAt"> · 发布于 {{ formatDate(detail.version.publishedAt) }}</template>
          </div>
        </div>
      </div>
      <el-tag v-if="detail && !editable" type="info" effect="plain" round>
        {{ detail.version.status === 'DRAFT' ? '当前账号无编辑权限' : '非草稿状态，只读查看' }}
      </el-tag>
      <el-tag v-else-if="detail" type="success" effect="plain" round>草稿编辑中</el-tag>
    </div>

    <template v-if="detail">
      <div class="edit-grid">
        <div class="vp-card block">
          <h3 class="block-title"><el-icon><EditPen /></el-icon> 基本信息</h3>
          <el-form label-position="top">
            <div class="two-col">
              <el-form-item label="版本号（语义化版本）">
                <el-input v-model="form.versionNo" :disabled="!editable" />
              </el-form-item>
              <el-form-item label="发布通道">
                <el-select v-model="form.channel" :disabled="!editable" style="width: 100%">
                  <el-option label="稳定版 STABLE" value="STABLE" />
                  <el-option label="测试版 BETA" value="BETA" />
                  <el-option label="预览版 ALPHA" value="ALPHA" />
                </el-select>
              </el-form-item>
            </div>
            <el-form-item label="发布日期">
              <el-date-picker v-model="form.releaseDate" type="date" value-format="YYYY-MM-DD" :disabled="!editable"
                              placeholder="发布时若为空自动填当天" style="width: 260px" />
            </el-form-item>
            <el-form-item label="更新日志（支持 Markdown）">
              <el-input v-model="form.releaseNotes" type="textarea" :rows="7" :disabled="!editable" placeholder="## 新特性&#10;- ..." />
            </el-form-item>
            <div v-if="editable" class="actions-right">
              <el-button type="primary" :loading="saving" @click="saveBasic">保存基本信息</el-button>
            </div>
          </el-form>
          <template v-if="!editable && detail.version.releaseNotes">
            <h4 class="sub-title">更新日志预览</h4>
            <MarkdownView :content="detail.version.releaseNotes" />
          </template>
        </div>

        <div class="vp-card block">
          <h3 class="block-title"><el-icon><CircleCheck /></el-icon> 状态流转与审核记录</h3>
          <div class="flow">
            <span v-for="(label, idx) in ['草稿', '待审核', '待发布', '已发布']" :key="label"
                  class="flow-step" :class="{ active: ['DRAFT', 'PENDING', 'APPROVED', 'RELEASED'].indexOf(detail.version.status) >= idx }">
              {{ label }}<el-icon v-if="idx < 3" class="flow-arrow"><Right /></el-icon>
            </span>
          </div>
          <div v-if="detail.version.status === 'DRAFT'" class="status-tip">草稿状态：可编辑信息、上传文件、声明依赖；完成后请在版本列表点击「提交审核」。</div>
          <div v-else-if="detail.version.status === 'PENDING'" class="status-tip warn">待审核：草稿已锁定，等待审核员在审核工作台通过或驳回。</div>
          <div v-else-if="detail.version.status === 'APPROVED'" class="status-tip info">审核已通过：等待具备发布权限的角色点击「发布」后对所有用户可见。</div>
          <div v-else-if="detail.version.status === 'RELEASED'" class="status-tip ok">已发布：用户可查看并下载；如需下线请使用弃用或召回。</div>
          <div v-else-if="detail.version.status === 'DEPRECATED'" class="status-tip warn">已弃用：仍可下载但标记不推荐；可召回。</div>
          <div v-else-if="detail.version.status === 'YANKED'" class="status-tip danger">已召回：禁止新下载与新实例引用。</div>
          <div class="review-list">
            <div v-if="detail.reviews.length === 0" class="muted" style="font-size: 13px">暂无审核记录</div>
            <div v-for="r in detail.reviews" :key="r.id" class="review-item">
              <div class="review-head">
                <el-tag :type="r.result === 'APPROVED' ? 'success' : 'danger'" size="small" effect="light">
                  {{ r.result === 'APPROVED' ? '审核通过' : '审核驳回' }}
                </el-tag>
                <span class="muted" style="font-size: 12px">审核员 #{{ r.reviewerId }} · {{ formatDate(r.createdAt) }}</span>
              </div>
              <div class="review-comment">{{ r.comment || '无附加意见' }}</div>
            </div>
          </div>
        </div>
      </div>

      <div class="vp-card block" style="margin-top: 18px">
        <div class="block-head">
          <h3 class="block-title" style="margin: 0"><el-icon><FolderOpened /></el-icon> 制品文件 <span class="count-pill">{{ detail.files.length }}</span></h3>
          <div v-if="editable" class="upload-area">
            <el-switch v-model="uploadPrimary" active-text="上传后设为主文件" />
            <el-upload :show-file-list="false" :http-request="handleUpload" :disabled="uploading">
              <el-button type="primary" :loading="uploading"><el-icon><Upload /></el-icon> 上传文件</el-button>
            </el-upload>
          </div>
        </div>
        <el-table :data="detail.files" empty-text="还没有上传制品文件">
          <el-table-column label="文件名" min-width="240">
            <template #default="{ row }">
              <b>{{ row.fileName }}</b>
              <el-tag v-if="row.isPrimary === 1" size="small" type="success" effect="light" style="margin-left: 8px">主文件</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="大小" width="100">
            <template #default="{ row }">{{ formatBytes(row.size) }}</template>
          </el-table-column>
          <el-table-column label="SHA-256" min-width="190">
            <template #default="{ row }">
              <el-tooltip :content="row.sha256" placement="top">
                <span class="mono">{{ shortHash(row.sha256, 24) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="上传时间" width="170">
            <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column v-if="editable" label="操作" width="86" fixed="right">
            <template #default="{ row }">
              <el-button link type="danger" @click="deleteFile(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="vp-card block" style="margin-top: 18px">
        <div class="block-head">
          <h3 class="block-title" style="margin: 0"><el-icon><Share /></el-icon> 依赖声明 <span class="count-pill">{{ editable ? relations.length : detail.dependencies.length }}</span></h3>
          <el-button v-if="editable" type="primary" :loading="savingDeps" @click="saveDependencies">保存依赖声明</el-button>
        </div>
        <DependencyEditor v-if="editable" v-model="relations" />
        <el-table v-else :data="detail.dependencies" empty-text="未声明依赖">
          <el-table-column label="依赖包" min-width="240">
            <template #default="{ row }"><span class="mono">{{ row.namespace }}:{{ row.packageName }}</span></template>
          </el-table-column>
          <el-table-column label="版本约束" min-width="180">
            <template #default="{ row }">
              <span v-if="row.targetVersion" class="mono">指定 v{{ row.targetVersion }}</span>
              <span v-else class="mono">{{ row.versionRange }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.required ? 'danger' : 'info'" size="small" effect="light" round>{{ row.required ? '必选' : '可选' }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-if="!editable" class="readonly-note">
        <el-icon><InfoFilled /></el-icon>
        当前为只读视图：只有草稿状态且具备「维护软件与版本草稿」权限的账号可以修改本页内容。
      </div>
    </template>
    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="版本不存在">
        <el-button type="primary" @click="router.push('/admin/softwares')">返回软件管理</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.head {
  padding: 18px 22px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}
.head-left { display: flex; align-items: center; gap: 12px; }
.head-title { font-size: 18px; font-weight: 700; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ver { color: var(--vp-primary); }
.edit-grid { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(0, 1fr); gap: 18px; align-items: start; }
.block { padding: 22px 24px; }
.block-title { display: flex; align-items: center; gap: 8px; margin: 0 0 16px; font-size: 16px; }
.block-title .el-icon { color: var(--vp-primary); }
.block-head { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 14px; }
.count-pill { background: #eef4ff; color: var(--vp-primary); border-radius: 999px; font-size: 12px; padding: 1px 9px; font-weight: 600; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.actions-right { display: flex; justify-content: flex-end; }
.sub-title { font-size: 13.5px; color: #33445e; margin: 18px 0 8px; }
.upload-area { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; }
.flow { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; margin-bottom: 14px; }
.flow-step { font-size: 12.5px; color: #9aa9bc; background: #f2f5f9; border-radius: 999px; padding: 5px 11px; display: inline-flex; align-items: center; gap: 3px; }
.flow-step.active { background: #e8f1ff; color: var(--vp-primary); font-weight: 600; }
.flow-arrow { color: #c1ccda; margin-left: 2px; }
.status-tip { font-size: 13px; line-height: 1.75; border-radius: 10px; padding: 10px 13px; background: #f4f7fb; color: #4d607a; margin-bottom: 16px; }
.status-tip.warn { background: #fff8e9; color: #93600d; }
.status-tip.info { background: #eef5ff; color: #2358a8; }
.status-tip.ok { background: #eafaf5; color: #0d7a60; }
.status-tip.danger { background: #fff0f0; color: #b42d2d; }
.review-list { display: grid; gap: 10px; }
.review-item { border: 1px solid var(--vp-border); border-radius: 10px; padding: 11px 13px; background: #fbfdff; }
.review-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 6px; }
.review-comment { font-size: 13px; color: #40536e; line-height: 1.65; }
.readonly-note { margin-top: 16px; display: flex; align-items: center; gap: 7px; color: #6b7e96; font-size: 12.8px; background: #f6f9fd; border: 1px dashed #cfdbeb; border-radius: 10px; padding: 10px 14px; }
@media (max-width: 1000px) { .edit-grid { grid-template-columns: 1fr; } }
@media (max-width: 600px) { .two-col { grid-template-columns: 1fr; } }
</style>
