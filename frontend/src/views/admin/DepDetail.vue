<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type UploadRequestOptions } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DependencyEditor from '@/components/DependencyEditor.vue'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  DEP_CATEGORY_LABELS, VERSION_STATUS_LABELS,
  type DepFile, type DepPackageDetail, type DepVersion, type DepVersionDetail, type RelationRow
} from '@/types'
import { formatBytes, formatDate, shortHash } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const packageId = computed(() => Number(route.params.id))
const loading = ref(false)
const detail = ref<DepPackageDetail | null>(null)

const drawer = reactive({
  visible: false, loading: false, savingBasic: false, uploading: false, savingDeps: false,
  form: { version: '', releaseNotes: '' }, relations: [] as RelationRow[], detail: null as DepVersionDetail | null
})
const createDialog = reactive({ visible: false, saving: false })
const createForm = reactive({ version: '', releaseNotes: '' })

const canWrite = computed(() => auth.has('dep:write'))
const canPublish = computed(() => auth.has('dep:publish'))
const editable = computed(() => drawer.detail?.version.status === 'DRAFT' && canWrite.value)
const drawerTitle = computed(() => {
  if (!drawer.detail) return '版本详情'
  return `${drawer.detail.pkg.namespace}:${drawer.detail.pkg.name} · v${drawer.detail.version.version}`
})

async function loadPackage() {
  loading.value = true
  try {
    detail.value = await api.get<DepPackageDetail>(`/admin/dep-packages/${packageId.value}`)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

async function refreshPackage() {
  try {
    detail.value = await api.get<DepPackageDetail>(`/admin/dep-packages/${packageId.value}`)
  } catch {
    // ignore
  }
}

watch(packageId, () => {
  drawer.visible = false
  drawer.detail = null
  loadPackage()
}, { immediate: true })

function openCreate() {
  createForm.version = ''
  createForm.releaseNotes = ''
  createDialog.visible = true
}

async function createVersion() {
  if (!/^[0-9]+\.[0-9]+\.[0-9]+([-+][0-9A-Za-z.-]+)?$/.test(createForm.version.trim())) {
    ElMessage.warning('版本号需为语义化版本，如 1.2.0')
    return
  }
  createDialog.saving = true
  try {
    const created = await api.post<DepVersion>(`/admin/dep-packages/${packageId.value}/versions`, {
      version: createForm.version.trim(), releaseNotes: createForm.releaseNotes || null
    })
    ElMessage.success('依赖版本草稿已创建，请上传文件并维护传递依赖后发布')
    createDialog.visible = false
    await refreshPackage()
    const found = detail.value?.versions.find((v) => v.id === created.id) || created
    await openVersion(found)
  } finally {
    createDialog.saving = false
  }
}

async function openVersion(version: DepVersion) {
  drawer.visible = true
  await loadVersion(version.id)
}

async function loadVersion(versionId: number) {
  drawer.loading = true
  try {
    const data = await api.get<DepVersionDetail>(`/admin/dep-versions/${versionId}`)
    drawer.detail = data
    drawer.form.version = data.version.version
    drawer.form.releaseNotes = data.version.releaseNotes || ''
    drawer.relations = data.dependencies.map((d) => ({
      targetPackageId: d.targetPackageId,
      targetVersionId: d.targetVersionId || null,
      versionRange: d.versionRange || null,
      required: d.required,
      packageLabel: `${d.namespace}:${d.packageName}`,
      targetVersionLabel: d.targetVersion || undefined
    }))
  } catch {
    drawer.detail = null
  } finally {
    drawer.loading = false
  }
}

async function reloadDrawer() {
  if (drawer.detail) {
    await loadVersion(drawer.detail.version.id)
    await refreshPackage()
  }
}

async function saveBasic() {
  if (!drawer.detail) return
  if (!/^[0-9]+\.[0-9]+\.[0-9]+([-+][0-9A-Za-z.-]+)?$/.test(drawer.form.version.trim())) {
    ElMessage.warning('版本号需为语义化版本，如 1.2.0')
    return
  }
  drawer.savingBasic = true
  try {
    await api.put(`/admin/dep-versions/${drawer.detail.version.id}`, {
      version: drawer.form.version.trim(), releaseNotes: drawer.form.releaseNotes || null
    })
    ElMessage.success('依赖版本信息已保存')
    await reloadDrawer()
  } finally {
    drawer.savingBasic = false
  }
}

async function handleUpload(options: UploadRequestOptions) {
  if (!drawer.detail) return
  const file = options.file as File
  if (file.size > 200 * 1024 * 1024) {
    ElMessage.warning('单个文件不能超过 200MB')
    return
  }
  drawer.uploading = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    await api.post(`/admin/dep-versions/${drawer.detail.version.id}/files`, fd, { timeout: 120000 })
    ElMessage.success(`文件 ${file.name} 上传成功`)
    await reloadDrawer()
  } finally {
    drawer.uploading = false
  }
}

async function deleteFile(file: DepFile) {
  if (!drawer.detail) return
  try {
    await ElMessageBox.confirm(`确定删除依赖文件 ${file.fileName} 吗？`, '删除文件', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/admin/dep-versions/${drawer.detail.version.id}/files/${file.id}`)
  ElMessage.success('文件已删除')
  await reloadDrawer()
}

async function saveDependencies() {
  if (!drawer.detail) return
  drawer.savingDeps = true
  try {
    await api.put(`/admin/dep-versions/${drawer.detail.version.id}/dependencies`, drawer.relations.map((r) => ({
      targetPackageId: r.targetPackageId,
      targetVersionId: r.targetVersionId || null,
      versionRange: r.versionRange || null,
      required: r.required
    })))
    ElMessage.success('传递依赖已保存')
    await reloadDrawer()
  } finally {
    drawer.savingDeps = false
  }
}

async function action(type: 'publish' | 'deprecate' | 'yank') {
  if (!drawer.detail) return
  const meta = {
    publish: { title: '发布依赖版本', text: `发布后 ${drawerTitle.value} 将对所有用户可下载，并参与实例依赖解析。确定发布？`, ok: '确认发布' },
    deprecate: { title: '弃用依赖版本', text: '弃用后仍可下载但不再被新的依赖解析选中，确定弃用？', ok: '确认弃用' },
    yank: { title: '召回依赖版本', text: '召回后将禁止新下载，已有实例的锁定清单会失效，确定召回？', ok: '确认召回' }
  }[type]
  try {
    await ElMessageBox.confirm(meta.text, meta.title, { type: type === 'yank' ? 'error' : 'warning', confirmButtonText: meta.ok })
  } catch {
    return
  }
  await api.post(`/admin/dep-versions/${drawer.detail.version.id}/${type}`)
  ElMessage.success(`${meta.title}成功`)
  await reloadDrawer()
}

function statusTag(status: string) {
  if (status === 'RELEASED') return 'success'
  if (status === 'DEPRECATED') return 'warning'
  if (status === 'YANKED') return 'danger'
  return 'info'
}
</script>

<template>
  <div>
    <div class="vp-card head">
      <div class="head-left">
        <el-button circle plain @click="router.push('/admin/dependencies')"><el-icon><ArrowLeft /></el-icon></el-button>
        <div v-if="detail">
          <div class="head-title">
            {{ detail.pkg.namespace }}:{{ detail.pkg.name }}
            <el-tag size="small" effect="plain" round>{{ DEP_CATEGORY_LABELS[detail.pkg.category] || detail.pkg.category }}</el-tag>
            <el-tag :type="detail.pkg.status === 'ACTIVE' ? 'success' : 'info'" size="small">{{ detail.pkg.status === 'ACTIVE' ? '启用' : '已归档' }}</el-tag>
          </div>
          <div class="muted" style="font-size: 12.5px; margin-top: 3px">{{ detail.pkg.displayName }} · {{ detail.pkg.description }}</div>
        </div>
      </div>
      <el-button v-if="canWrite" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建依赖版本草稿</el-button>
    </div>

    <div v-loading="loading" class="vp-card panel">
      <div class="toolbar">
        <b style="font-size: 15px">依赖版本</b>
        <el-tag effect="plain" round>{{ detail?.versions.length || 0 }} 个</el-tag>
        <div class="spacer"></div>
        <span class="muted" style="font-size: 12.5px">点击「管理」查看或编辑版本的文件与传递依赖</span>
      </div>
      <el-table :data="detail?.versions || []" stripe empty-text="还没有依赖版本">
        <el-table-column label="版本" width="150">
          <template #default="{ row }"><b style="font-size: 15px">v{{ row.version }}</b></template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="light">{{ VERSION_STATUS_LABELS[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="releaseNotes" label="版本说明" min-width="260" show-overflow-tooltip />
        <el-table-column label="发布时间" width="170">
          <template #default="{ row }">{{ formatDate(row.publishedAt) }}</template>
        </el-table-column>
        <el-table-column label="最近更新" width="170">
          <template #default="{ row }">{{ formatDate(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openVersion(row)">{{ row.status === 'DRAFT' && canWrite ? '编辑' : '管理' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="drawer.visible" size="760px" :title="drawerTitle" destroy-on-close>
      <div v-loading="drawer.loading" class="drawer-body">
        <template v-if="drawer.detail">
          <div class="d-head">
            <div>
              <div class="d-title">v{{ drawer.detail.version.version }}</div>
              <div class="muted" style="font-size: 12.5px">
                发布于 {{ formatDate(drawer.detail.version.publishedAt) }} · 下载次数 {{ drawer.detail.downloadCount }}
              </div>
            </div>
            <el-tag :type="statusTag(drawer.detail.version.status)" effect="light" round>{{ VERSION_STATUS_LABELS[drawer.detail.version.status] || drawer.detail.version.status }}</el-tag>
          </div>

          <div class="d-section">
            <h4 class="d-title-sm"><el-icon><EditPen /></el-icon> 基本信息</h4>
            <template v-if="editable">
              <el-form label-position="top">
                <el-form-item label="版本号（语义化版本）">
                  <el-input v-model="drawer.form.version" style="max-width: 280px" />
                </el-form-item>
                <el-form-item label="版本说明（支持 Markdown）">
                  <el-input v-model="drawer.form.releaseNotes" type="textarea" :rows="4" />
                </el-form-item>
                <el-button type="primary" :loading="drawer.savingBasic" @click="saveBasic">保存基本信息</el-button>
              </el-form>
            </template>
            <template v-else>
              <MarkdownView :content="drawer.detail.version.releaseNotes" />
              <div v-if="drawer.detail.version.status !== 'DRAFT'" class="muted" style="font-size: 12.5px; margin-top: 8px">该版本已不是草稿状态，仅可读。</div>
              <div v-else class="muted" style="font-size: 12.5px; margin-top: 8px">当前账号没有依赖维护权限，仅可读。</div>
            </template>
          </div>

          <div class="d-section">
            <div class="d-head-row">
              <h4 class="d-title-sm" style="margin: 0"><el-icon><FolderOpened /></el-icon> 依赖文件 <span class="count-pill">{{ drawer.detail.files.length }}</span></h4>
              <el-upload v-if="editable" :show-file-list="false" :http-request="handleUpload" :disabled="drawer.uploading">
                <el-button type="primary" plain size="small" :loading="drawer.uploading"><el-icon><Upload /></el-icon> 上传依赖文件</el-button>
              </el-upload>
            </div>
            <el-table :data="drawer.detail.files" size="small" empty-text="还没有依赖文件，发布前必须上传">
              <el-table-column label="文件名" min-width="200">
                <template #default="{ row }"><b>{{ row.fileName }}</b></template>
              </el-table-column>
              <el-table-column label="大小" width="90">
                <template #default="{ row }">{{ formatBytes(row.size) }}</template>
              </el-table-column>
              <el-table-column label="SHA-256" min-width="160">
                <template #default="{ row }">
                  <el-tooltip :content="row.sha256" placement="top"><span class="mono">{{ shortHash(row.sha256, 20) }}</span></el-tooltip>
                </template>
              </el-table-column>
              <el-table-column v-if="editable" label="操作" width="70" align="center">
                <template #default="{ row }">
                  <el-button link type="danger" @click="deleteFile(row)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="d-section">
            <div class="d-head-row">
              <h4 class="d-title-sm" style="margin: 0"><el-icon><Share /></el-icon> 传递依赖 <span class="count-pill">{{ editable ? drawer.relations.length : drawer.detail.dependencies.length }}</span></h4>
              <el-button v-if="editable" type="primary" plain size="small" :loading="drawer.savingDeps" @click="saveDependencies">保存传递依赖</el-button>
            </div>
            <DependencyEditor v-if="editable" v-model="drawer.relations" :exclude-package-id="drawer.detail.pkg.id" />
            <el-table v-else :data="drawer.detail.dependencies" size="small" empty-text="没有传递依赖">
              <el-table-column label="依赖包" min-width="220">
                <template #default="{ row }"><span class="mono">{{ row.namespace }}:{{ row.packageName }}</span></template>
              </el-table-column>
              <el-table-column label="版本约束" min-width="150">
                <template #default="{ row }">
                  <span v-if="row.targetVersion" class="mono">指定 v{{ row.targetVersion }}</span>
                  <span v-else class="mono">{{ row.versionRange }}</span>
                </template>
              </el-table-column>
              <el-table-column label="类型" width="80" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.required ? 'danger' : 'info'" size="small" effect="light" round>{{ row.required ? '必选' : '可选' }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div v-if="canPublish" class="d-section d-actions">
            <h4 class="d-title-sm"><el-icon><Promotion /></el-icon> 发布流转</h4>
            <div class="flow-tip">
              依赖版本发布后即公开可下载；弃用后保留下载但不参与新解析；召回后禁止新下载。
            </div>
            <div class="action-row">
              <el-button v-if="drawer.detail.version.status === 'DRAFT'" type="success" round @click="action('publish')">
                <el-icon class="el-icon--left"><Promotion /></el-icon> 发布此依赖版本
              </el-button>
              <el-button v-if="drawer.detail.version.status === 'RELEASED'" type="warning" plain round @click="action('deprecate')">弃用</el-button>
              <el-button v-if="['RELEASED', 'DEPRECATED'].includes(drawer.detail.version.status)" type="danger" plain round @click="action('yank')">召回</el-button>
              <span v-if="drawer.detail.version.status === 'DRAFT' && editable" class="muted" style="font-size: 12.5px">发布前请确认已保存文件与传递依赖</span>
              <span v-if="drawer.detail.version.status === 'YANKED'" class="muted" style="font-size: 12.5px">该版本已召回，不可再发布</span>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="createDialog.visible" title="新建依赖版本草稿" width="540px">
      <el-form label-position="top">
        <el-form-item label="版本号（语义化版本）" required>
          <el-input v-model="createForm.version" placeholder="如 1.2.0" />
        </el-form-item>
        <el-form-item label="版本说明（支持 Markdown）">
          <el-input v-model="createForm.releaseNotes" type="textarea" :rows="4" placeholder="本版本的变化说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.saving" @click="createVersion">创建草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  padding: 18px 22px; display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 18px;
}
.head-left { display: flex; align-items: center; gap: 12px; min-width: 0; }
.head-title { font-size: 18px; font-weight: 700; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.panel { padding: 20px 22px; }
.drawer-body { min-height: 300px; }
.d-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.d-title { font-size: 21px; font-weight: 700; margin-bottom: 3px; }
.d-section { border-top: 1px solid #edf1f6; padding: 16px 0 4px; margin-top: 6px; }
.d-title-sm { display: flex; align-items: center; gap: 7px; font-size: 14.5px; margin: 0 0 12px; color: #24344d; }
.d-title-sm .el-icon { color: var(--vp-primary); }
.d-head-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.count-pill { background: #eef4ff; color: var(--vp-primary); border-radius: 999px; font-size: 12px; padding: 1px 9px; font-weight: 600; }
.d-actions { padding-top: 18px; }
.flow-tip { font-size: 12.5px; color: #6b7e96; margin-bottom: 12px; line-height: 1.7; }
.action-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
</style>

