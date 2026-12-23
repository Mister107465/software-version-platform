<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import ResolutionView from '@/components/ResolutionView.vue'
import {
  CHANNEL_LABELS, SOFTWARE_CATEGORY_LABELS, VERSION_STATUS_LABELS,
  type InstanceVO, type ResolutionResult, type SoftwareVersion, type SoftwareVO
} from '@/types'
import { formatDate } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const softwares = ref<SoftwareVO[]>([])
const selectedSoftwareId = ref<number | undefined>(undefined)
const versions = ref<SoftwareVersion[]>([])
const versionsLoading = ref(false)
const selectedVersionId = ref<number | undefined>(undefined)
const preview = ref<ResolutionResult | null>(null)
const previewLoading = ref(false)
const submitting = ref(false)
const errorDialogVisible = ref(false)
const resolutionError = ref<ResolutionResult | null>(null)
const form = reactive({ name: '', description: '', visibility: 'PRIVATE' })

const selectedSoftware = computed(() => softwares.value.find((s) => s.id === selectedSoftwareId.value) || null)
const selectedVersion = computed(() => versions.value.find((v) => v.id === selectedVersionId.value) || null)

onMounted(async () => {
  loading.value = true
  try {
    softwares.value = await api.get<SoftwareVO[]>('/softwares')
  } finally {
    loading.value = false
  }
})

watch(selectedSoftwareId, async (id) => {
  selectedVersionId.value = undefined
  versions.value = []
  preview.value = null
  if (!id) return
  versionsLoading.value = true
  try {
    versions.value = await api.get<SoftwareVersion[]>(`/softwares/${id}/versions`)
  } finally {
    versionsLoading.value = false
  }
})

watch(selectedVersionId, async (vid) => {
  preview.value = null
  if (!vid) return
  previewLoading.value = true
  try {
    preview.value = await api.post<ResolutionResult>('/resolution/preview', { versionId: vid })
  } catch {
    preview.value = null
  } finally {
    previewLoading.value = false
  }
})

function pickSoftware(id: number) {
  selectedSoftwareId.value = id
}

function pickVersion(id: number) {
  selectedVersionId.value = id
}

function channelTag(channel: string) {
  return channel === 'STABLE' ? 'success' : channel === 'BETA' ? 'warning' : 'info'
}

async function submit() {
  if (!selectedSoftwareId.value || !selectedVersionId.value) {
    ElMessage.warning('请先选择软件与版本')
    return
  }
  if (!form.name.trim()) {
    ElMessage.warning('请填写实例名称')
    return
  }
  if (preview.value && !preview.value.success) {
    ElMessage.warning('该版本当前依赖解析未通过，暂时无法创建实例')
    return
  }
  submitting.value = true
  try {
    const created = await api.post<InstanceVO>('/instances', {
      name: form.name.trim(),
      softwareId: selectedSoftwareId.value,
      versionId: selectedVersionId.value,
      description: form.description || null,
      visibility: form.visibility
    })
    ElMessage.success(`实例「${created.name}」创建成功，已锁定 ${created.resolution?.resolved.length ?? 0} 个依赖`)
    router.push(`/instances/${created.id}`)
  } catch (err: any) {
    if (err?.data && Array.isArray(err.data.issues)) {
      resolutionError.value = err.data
      errorDialogVisible.value = true
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/instances' }">我的实例</el-breadcrumb-item>
      <el-breadcrumb-item>创建实例</el-breadcrumb-item>
    </el-breadcrumb>
    <h1 class="page-title">创建实例</h1>
    <p class="page-subtitle">三步完成：选择软件与版本 → 预览依赖解析结果 → 填写实例信息。创建成功后平台会自动锁定依赖清单。</p>

    <div class="vp-card block">
      <div class="step-title"><span class="step-no">1</span> 选择软件与版本</div>
      <div class="soft-pick">
        <div v-for="s in softwares" :key="s.id" class="soft-choice" :class="{ active: selectedSoftwareId === s.id }" @click="pickSoftware(s.id)">
          <div class="choice-icon">{{ s.name.slice(0, 1) }}</div>
          <div class="choice-info">
            <b>{{ s.name }}</b>
            <span>{{ SOFTWARE_CATEGORY_LABELS[s.category] || s.category }} · 最新稳定版 {{ s.latestVersion ? 'v' + s.latestVersion : '暂无' }}</span>
          </div>
          <el-icon v-if="selectedSoftwareId === s.id" class="choice-check"><CircleCheckFilled /></el-icon>
        </div>
      </div>
      <div v-if="!selectedSoftwareId" class="muted hint-line">请先选择一个软件</div>

      <div v-if="selectedSoftwareId" v-loading="versionsLoading" class="versions-pick">
        <div v-if="versions.length === 0 && !versionsLoading" class="muted hint-line">该软件暂无已发布的版本。</div>
        <div v-for="v in versions" :key="v.id" class="version-choice" :class="{ active: selectedVersionId === v.id }" @click="pickVersion(v.id)">
          <div class="version-choice-head">
            <b>v{{ v.versionNo }}</b>
            <el-tag size="small" :type="channelTag(v.channel)" effect="light" round>{{ CHANNEL_LABELS[v.channel] || v.channel }}</el-tag>
            <el-tag v-if="v.status === 'DEPRECATED'" size="small" type="warning" effect="plain" round>{{ VERSION_STATUS_LABELS[v.status] }}</el-tag>
            <span class="muted version-date">{{ v.releaseDate || formatDate(v.publishedAt).slice(0, 10) }}</span>
          </div>
          <div class="version-note">{{ (v.releaseNotes || '').replace(/[#*`>\-]/g, '').replace(/\s+/g, ' ').slice(0, 110) }}</div>
        </div>
      </div>
    </div>

    <div v-if="selectedVersionId" class="vp-card block">
      <div class="step-title"><span class="step-no">2</span> 依赖解析预览
        <span class="step-sub">平台自动选择满足全部约束的最高已发布版本，并展开传递依赖</span>
      </div>
      <div v-loading="previewLoading">
        <ResolutionView v-if="preview" :result="preview" show-trace />
        <div v-else-if="!previewLoading" class="muted hint-line">选择版本后会自动预览解析结果。</div>
      </div>
    </div>

    <div class="vp-card block">
      <div class="step-title"><span class="step-no">3</span> 填写实例信息</div>
      <el-form label-position="top" class="inst-form">
        <el-form-item label="实例名称" required>
          <el-input v-model="form.name" maxlength="128" placeholder="如 我的幻境生存实例" style="max-width: 520px" />
        </el-form-item>
        <el-form-item label="备注（选填）">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" placeholder="记录这个实例的用途、玩法或配置要点" style="max-width: 640px" />
        </el-form-item>
        <el-form-item label="可见性">
          <el-radio-group v-model="form.visibility">
            <el-radio value="PRIVATE">仅自己可见</el-radio>
            <el-radio value="PUBLIC">公开只读（其他登录用户可查看锁定清单与启动方案）</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <div class="submit-row">
        <el-button round @click="router.push('/instances')">取消</el-button>
        <el-button type="primary" size="large" round :loading="submitting" :disabled="!selectedSoftwareId || !selectedVersionId || (preview !== null && !preview.success)"
                   @click="submit">
          <el-icon class="el-icon--left"><MagicStick /></el-icon> 创建实例并锁定依赖
        </el-button>
      </div>
      <div class="muted" style="font-size: 12px; margin-top: 10px">
        当前选择：{{ selectedSoftware?.name || '-' }} {{ selectedVersion ? 'v' + selectedVersion.versionNo : '' }}。创建后可在实例工作台调整配置、手动增删依赖并生成启动方案。
      </div>
    </div>

    <el-dialog v-model="errorDialogVisible" title="依赖解析失败，无法创建实例" width="640px">
      <ResolutionView v-if="resolutionError" :result="resolutionError" />
      <template #footer>
        <el-button type="primary" @click="errorDialogVisible = false">我知道了，调整版本</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.crumb { margin-bottom: 16px; }
.block { padding: 22px 24px; margin-bottom: 18px; }
.step-title {
  display: flex; align-items: center; gap: 9px; font-size: 16px; font-weight: 700; margin-bottom: 16px;
}
.step-sub { font-size: 12px; font-weight: 400; color: var(--vp-muted); margin-left: 4px; }
.step-no {
  width: 25px; height: 25px; border-radius: 50%; background: var(--vp-primary); color: #fff;
  font-size: 13px; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0;
}
.soft-pick { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; }
.soft-choice {
  display: flex; align-items: center; gap: 11px; padding: 13px 14px; border-radius: 12px;
  border: 1.5px solid var(--vp-border); cursor: pointer; transition: all 0.16s ease; background: #fff;
}
.soft-choice:hover { border-color: #b7d0ff; background: #fafdff; }
.soft-choice.active { border-color: var(--vp-primary); background: #f2f7ff; box-shadow: 0 8px 20px rgba(31, 111, 235, 0.1); }
.choice-icon {
  width: 40px; height: 40px; border-radius: 11px; flex-shrink: 0; color: #fff; font-weight: 800;
  background: linear-gradient(135deg, #1f6feb, #13b8a6); display: flex; align-items: center; justify-content: center;
}
.choice-info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.choice-info b { font-size: 14.5px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.choice-info span { font-size: 12px; color: var(--vp-muted); }
.choice-check { color: var(--vp-primary); font-size: 20px; flex-shrink: 0; }
.versions-pick { margin-top: 16px; display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 11px; }
.version-choice {
  border: 1.5px solid var(--vp-border); border-radius: 12px; padding: 13px 14px; cursor: pointer; background: #fff; transition: all 0.16s ease;
}
.version-choice:hover { border-color: #b7d0ff; }
.version-choice.active { border-color: var(--vp-primary); background: #f2f7ff; }
.version-choice-head { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; margin-bottom: 6px; }
.version-choice-head b { font-size: 15.5px; color: #0d1b2f; }
.version-date { margin-left: auto; font-size: 11.5px; }
.version-note { font-size: 12.3px; color: #64778f; line-height: 1.6; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.hint-line { font-size: 13px; padding: 6px 2px; }
.inst-form { max-width: 700px; }
.submit-row { display: flex; gap: 10px; align-items: center; margin-top: 4px; }
.submit-row .el-button + .el-button { margin-left: 0; }
</style>
