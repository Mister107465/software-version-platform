<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import {
  CHANNEL_LABELS, VERSION_STATUS_LABELS, type SoftwareVersion, type SoftwareVO
} from '@/types'
import { formatDate } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const softwareId = computed(() => Number(route.params.id))
const loading = ref(false)
const software = ref<SoftwareVO | null>(null)
const versions = ref<SoftwareVersion[]>([])
const statusFilter = ref('')

const canWrite = computed(() => auth.has('version:write'))
const canSubmit = computed(() => auth.has('version:submit'))
const canReview = computed(() => auth.has('version:review'))
const canPublish = computed(() => auth.has('version:publish'))

const filtered = computed(() => statusFilter.value ? versions.value.filter((v) => v.status === statusFilter.value) : versions.value)
const statusTabs = [
  { value: '', label: '全部' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'PENDING', label: '待审核' },
  { value: 'APPROVED', label: '待发布' },
  { value: 'RELEASED', label: '已发布' },
  { value: 'DEPRECATED', label: '已弃用' },
  { value: 'YANKED', label: '已召回' }
]

const createDialog = reactive({ visible: false, saving: false })
const createForm = reactive({ versionNo: '', channel: 'STABLE', releaseDate: '', releaseNotes: '' })
const reviewDialog = reactive({ visible: false, saving: false, version: null as SoftwareVersion | null, approved: true, comment: '' })

async function load() {
  loading.value = true
  try {
    const [sw, vs] = await Promise.all([
      api.get<SoftwareVO>(`/admin/softwares/${softwareId.value}`),
      api.get<SoftwareVersion[]>('/admin/versions', { params: { softwareId: softwareId.value } })
    ])
    software.value = sw
    versions.value = vs
  } finally {
    loading.value = false
  }
}

watch(softwareId, load, { immediate: true })

function openCreate() {
  Object.assign(createForm, { versionNo: '', channel: 'STABLE', releaseDate: '', releaseNotes: '' })
  createDialog.visible = true
}

async function createVersion() {
  if (!/^[0-9]+\.[0-9]+\.[0-9]+([-+][0-9A-Za-z.-]+)?$/.test(createForm.versionNo.trim())) {
    ElMessage.warning('版本号需为语义化版本，如 1.2.0 或 1.2.0-beta.1')
    return
  }
  createDialog.saving = true
  try {
    await api.post(`/admin/softwares/${softwareId.value}/versions`, {
      versionNo: createForm.versionNo.trim(),
      channel: createForm.channel,
      releaseDate: createForm.releaseDate || null,
      releaseNotes: createForm.releaseNotes || null
    })
    ElMessage.success('版本草稿已创建，请继续上传文件与声明依赖')
    createDialog.visible = false
    await load()
  } finally {
    createDialog.saving = false
  }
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
function channelTag(channel: string) {
  return channel === 'STABLE' ? 'success' : channel === 'BETA' ? 'warning' : 'info'
}

async function simpleAction(row: SoftwareVersion, action: 'submit' | 'release' | 'deprecate' | 'yank') {
  const meta: Record<string, { title: string; text: string; ok: string }> = {
    submit: { title: '提交审核', text: `确定把版本 v${row.versionNo} 提交审核吗？提交后草稿将锁定，不能继续编辑。`, ok: '提交审核' },
    release: { title: '发布版本', text: `确定正式发布 v${row.versionNo} 吗？发布后所有用户可见并可下载。`, ok: '确认发布' },
    deprecate: { title: '弃用版本', text: `弃用后 v${row.versionNo} 仍可下载但会提示不推荐使用，确定弃用？`, ok: '确认弃用' },
    yank: { title: '召回版本', text: `召回后 v${row.versionNo} 将禁止新下载和新实例引用，现有实例启动预检会失败。此操作不可撤销，确定召回？`, ok: '确认召回' }
  }
  const m = meta[action]
  try {
    await ElMessageBox.confirm(m.text, m.title, { type: action === 'yank' ? 'error' : 'warning', confirmButtonText: m.ok })
  } catch {
    return
  }
  await api.post(`/admin/versions/${row.id}/${action}`)
  ElMessage.success(`${m.title}成功`)
  await load()
}

function openReview(row: SoftwareVersion) {
  reviewDialog.version = row
  reviewDialog.approved = true
  reviewDialog.comment = ''
  reviewDialog.visible = true
}

async function submitReview() {
  if (!reviewDialog.version) return
  if (!reviewDialog.approved && !reviewDialog.comment.trim()) {
    ElMessage.warning('驳回时请填写审核意见，方便发布者修改')
    return
  }
  reviewDialog.saving = true
  try {
    await api.post(`/admin/versions/${reviewDialog.version.id}/review`, {
      approved: reviewDialog.approved,
      comment: reviewDialog.comment || null
    })
    ElMessage.success(reviewDialog.approved ? '审核通过，等待发布' : '已驳回至草稿')
    reviewDialog.visible = false
    await load()
  } finally {
    reviewDialog.saving = false
  }
}
</script>

<template>
  <div>
    <div class="vp-card head">
      <div class="head-left">
        <el-button circle plain @click="router.push('/admin/softwares')"><el-icon><ArrowLeft /></el-icon></el-button>
        <div>
          <div class="head-title">
            {{ software?.name || '软件版本' }}
            <el-tag v-if="software" size="small" effect="plain" round>{{ software.status === 'ACTIVE' ? '上架中' : '已归档' }}</el-tag>
          </div>
          <div class="mono muted" style="font-size: 12px">{{ software?.code }}</div>
        </div>
      </div>
      <el-button v-if="canWrite" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建版本草稿</el-button>
    </div>

    <div class="vp-card panel">
      <div class="toolbar">
        <el-radio-group v-model="statusFilter" size="small">
          <el-radio-button v-for="t in statusTabs" :key="t.value" :value="t.value">{{ t.label }}</el-radio-button>
        </el-radio-group>
        <div class="spacer"></div>
        <span class="muted" style="font-size: 13px">共 {{ filtered.length }} 个版本</span>
      </div>
      <el-table v-loading="loading" :data="filtered" stripe>
        <el-table-column label="版本号" min-width="150">
          <template #default="{ row }"><b style="font-size: 15px">v{{ row.versionNo }}</b></template>
        </el-table-column>
        <el-table-column label="通道" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="channelTag(row.channel)" effect="light" round>{{ CHANNEL_LABELS[row.channel] || row.channel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="light">{{ VERSION_STATUS_LABELS[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布日期" width="120">
          <template #default="{ row }">{{ row.releaseDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="上线时间" width="170">
          <template #default="{ row }">{{ formatDate(row.publishedAt) }}</template>
        </el-table-column>
        <el-table-column label="最近更新" width="170">
          <template #default="{ row }">{{ formatDate(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="320" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canWrite && row.status === 'DRAFT'" link type="primary" @click="router.push(`/admin/versions/${row.id}/edit`)">编辑内容</el-button>
            <el-button v-else link type="primary" @click="router.push(`/admin/versions/${row.id}/edit`)">查看详情</el-button>
            <el-button v-if="row.status === 'DRAFT' && canSubmit" link type="success" @click="simpleAction(row, 'submit')">提交审核</el-button>
            <el-button v-if="row.status === 'PENDING' && canReview" link type="warning" @click="openReview(row)">审核</el-button>
            <el-button v-if="row.status === 'APPROVED' && canPublish" link type="success" @click="simpleAction(row, 'release')">发布</el-button>
            <el-button v-if="row.status === 'RELEASED' && canPublish" link type="warning" @click="simpleAction(row, 'deprecate')">弃用</el-button>
            <el-button v-if="['RELEASED', 'DEPRECATED'].includes(row.status) && canPublish" link type="danger" @click="simpleAction(row, 'yank')">召回</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && filtered.length === 0" class="empty-box">暂无符合条件的版本</div>
    </div>

    <el-dialog v-model="createDialog.visible" title="新建版本草稿" width="560px">
      <el-form label-position="top">
        <div class="two-col">
          <el-form-item label="版本号（语义化版本）" required>
            <el-input v-model="createForm.versionNo" placeholder="如 1.2.0 或 1.2.0-beta.1" />
          </el-form-item>
          <el-form-item label="发布通道">
            <el-select v-model="createForm.channel" style="width: 100%">
              <el-option label="稳定版 STABLE" value="STABLE" />
              <el-option label="测试版 BETA" value="BETA" />
              <el-option label="预览版 ALPHA" value="ALPHA" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="发布日期（选填）">
          <el-date-picker v-model="createForm.releaseDate" type="date" value-format="YYYY-MM-DD" placeholder="发布时若为空自动填当天" style="width: 100%" />
        </el-form-item>
        <el-form-item label="更新日志（支持 Markdown）">
          <el-input v-model="createForm.releaseNotes" type="textarea" :rows="5" placeholder="## 新特性&#10;- ..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.saving" @click="createVersion">创建草稿</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reviewDialog.visible" title="审核版本" width="540px">
      <div v-if="reviewDialog.version" class="review-info">
        <b>{{ software?.name }} v{{ reviewDialog.version.versionNo }}</b>
        <span class="muted" style="font-size: 12.5px"> · {{ CHANNEL_LABELS[reviewDialog.version.channel] }}</span>
      </div>
      <el-form label-position="top">
        <el-form-item label="审核结论">
          <el-radio-group v-model="reviewDialog.approved">
            <el-radio :value="true">通过（进入待发布状态）</el-radio>
            <el-radio :value="false">驳回（退回草稿）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="reviewDialog.approved ? '审核意见（选填）' : '驳回原因（必填）'">
          <el-input v-model="reviewDialog.comment" type="textarea" :rows="4" maxlength="1000" show-word-limit
                    placeholder="请填写审核意见" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewDialog.visible = false">取消</el-button>
        <el-button :type="reviewDialog.approved ? 'primary' : 'danger'" :loading="reviewDialog.saving" @click="submitReview">
          {{ reviewDialog.approved ? '通过审核' : '驳回' }}
        </el-button>
      </template>
    </el-dialog>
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
.head-title { font-size: 18px; font-weight: 700; display: flex; align-items: center; gap: 8px; }
.panel { padding: 20px 22px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.review-info { background: #f6f9fd; border-radius: 9px; padding: 11px 14px; margin-bottom: 16px; font-size: 14px; }
@media (max-width: 600px) { .two-col { grid-template-columns: 1fr; } }
</style>
