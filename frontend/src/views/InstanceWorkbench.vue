<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type UploadRequestOptions } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import ResolutionView from '@/components/ResolutionView.vue'
import {
  CHANNEL_LABELS, VERSION_STATUS_LABELS,
  type ConfigItem, type DepVersion, type DepPackage, type DepPackageDetail,
  type InstanceVO, type LaunchPrecheckReport, type LaunchRecordVO, type LogDetailVO, type LogFileVO,
  type ResolutionResult, type ResolvedDependency, type SoftwareVersion
} from '@/types'
import { formatBytes, formatDate, shortHash } from '@/utils/format'
import { copyText, downloadLaunchExport, downloadLogFile } from '@/utils/download'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const instance = ref<InstanceVO | null>(null)
const activeTab = ref('overview')
const isOwner = computed(() => !!instance.value && !!auth.user &&
  (auth.user.id === instance.value.ownerId || auth.user.roles.includes('ADMIN')))

onMounted(() => {
  const tab = route.query.tab
  if (typeof tab === 'string' && ['overview', 'dependencies', 'config', 'launch', 'logs'].includes(tab)) {
    activeTab.value = tab
  }
  loadInstance()
})
watch(id, () => { loadInstance() })

// ------------------------------------------------------------------ 实例信息
const editDialog = reactive({ visible: false, saving: false })
const editForm = reactive({ name: '', description: '', visibility: 'PRIVATE' })

async function loadInstance() {
  loading.value = true
  try {
    instance.value = await api.get<InstanceVO>(`/instances/${id.value}`)
    await Promise.all([loadConfig(), loadRecords(), isOwner.value ? loadLogs() : Promise.resolve()])
  } catch {
    instance.value = null
  } finally {
    loading.value = false
  }
}

function lockMeta(status: string) {
  if (status === 'VALID') return { type: 'success' as const, text: '依赖已锁定' }
  if (status === 'OUTDATED') return { type: 'danger' as const, text: '锁定已过期，请重新解析' }
  return { type: 'info' as const, text: '尚未解析' }
}

function openEdit() {
  if (!instance.value) return
  editForm.name = instance.value.name
  editForm.description = instance.value.description || ''
  editForm.visibility = instance.value.visibility
  editDialog.visible = true
}

async function saveEdit() {
  if (!editForm.name.trim()) {
    ElMessage.warning('请填写实例名称')
    return
  }
  editDialog.saving = true
  try {
    instance.value = await api.put<InstanceVO>(`/instances/${id.value}`, {
      name: editForm.name.trim(), description: editForm.description || null, visibility: editForm.visibility
    })
    ElMessage.success('实例信息已更新')
    editDialog.visible = false
  } finally {
    editDialog.saving = false
  }
}

async function copyInstance() {
  const created = await api.post<InstanceVO>(`/instances/${id.value}/copy`)
  ElMessage.success(`已复制为「${created.name}」`)
  router.push(`/instances/${created.id}`)
}

// ------------------------------------------------------------------ 依赖与锁定
const resolutionError = reactive({ visible: false, result: null as ResolutionResult | null, title: '依赖解析未通过' })
function showResolutionError(title: string, err: any): boolean {
  if (err?.data && Array.isArray(err.data.issues)) {
    resolutionError.title = title
    resolutionError.result = err.data
    resolutionError.visible = true
    return true
  }
  return false
}

const depDialog = reactive({ visible: false, packageId: undefined as number | undefined, versionId: undefined as number | undefined, saving: false })
const manualPackages = ref<DepPackage[]>([])
const manualVersions = reactive<Record<number, DepVersion[]>>({})
const manualVersionsLoading = ref(false)
const resolving = ref(false)

async function refreshLock() {
  resolving.value = true
  try {
    instance.value = await api.post<InstanceVO>(`/instances/${id.value}/resolve`)
    ElMessage.success('已按当前版本与手动依赖重新解析并刷新锁定清单')
    precheckReport.value = null
  } catch (err: any) {
    showResolutionError('重新解析失败', err)
  } finally {
    resolving.value = false
  }
}

async function openAddDependency() {
  depDialog.packageId = undefined
  depDialog.versionId = undefined
  if (manualPackages.value.length === 0) {
    const data = await api.get<{ records: DepPackage[] }>('/dep-packages', { params: { pageSize: 100 } })
    manualPackages.value = data.records
  }
  depDialog.visible = true
}

async function onManualPackageChange(packageId: number | undefined) {
  depDialog.versionId = undefined
  if (!packageId || manualVersions[packageId]) return
  manualVersionsLoading.value = true
  try {
    const detail = await api.get<DepPackageDetail>(`/dep-packages/${packageId}`)
    manualVersions[packageId] = detail.versions
  } catch {
    manualVersions[packageId] = []
  } finally {
    manualVersionsLoading.value = false
  }
}

async function addManual(packageId: number, versionId: number, fromDialog = false) {
  if (fromDialog) depDialog.saving = true
  try {
    instance.value = await api.post<InstanceVO>(`/instances/${id.value}/dependencies`, { packageId, versionId })
    ElMessage.success('依赖已更新并重新锁定')
    precheckReport.value = null
    depDialog.visible = false
  } catch (err: any) {
    showResolutionError('手动选择依赖后解析失败', err)
  } finally {
    if (fromDialog) depDialog.saving = false
  }
}

async function submitAddDependency() {
  if (!depDialog.packageId || !depDialog.versionId) {
    ElMessage.warning('请选择依赖包和版本')
    return
  }
  await addManual(depDialog.packageId, depDialog.versionId, true)
}

async function adoptSuggestion(s: { packageId: number; versionId: number }) {
  await addManual(s.packageId, s.versionId)
}

async function removeManual(dep: ResolvedDependency) {
  try {
    await ElMessageBox.confirm(`移除手动选择的依赖 ${dep.namespace}:${dep.packageName} @${dep.version} 吗？如果它仍被版本或传递依赖需要，会自动以自动依赖保留。`, '移除手动依赖', { type: 'warning' })
  } catch {
    return
  }
  try {
    instance.value = await api.delete<InstanceVO>(`/instances/${id.value}/dependencies/${dep.packageId}`)
    ElMessage.success('已移除手动依赖并重新解析')
    precheckReport.value = null
  } catch (err: any) {
    showResolutionError('移除手动依赖后解析失败', err)
  }
}
// 切换版本
const switchDialog = reactive({ visible: false, loading: false, saving: false, versionId: undefined as number | undefined })
const switchVersions = ref<SoftwareVersion[]>([])
async function openSwitchVersion() {
  if (!instance.value) return
  switchDialog.versionId = undefined
  switchDialog.visible = true
  switchDialog.loading = true
  try {
    switchVersions.value = await api.get<SoftwareVersion[]>(`/softwares/${instance.value.softwareId}/versions`)
  } finally {
    switchDialog.loading = false
  }
}
async function submitSwitchVersion() {
  if (!switchDialog.versionId) {
    ElMessage.warning('请选择目标版本')
    return
  }
  switchDialog.saving = true
  try {
    instance.value = await api.put<InstanceVO>(`/instances/${id.value}/version`, { versionId: switchDialog.versionId })
    ElMessage.success(`已切换到 v${instance.value.versionNo} 并重新锁定依赖`)
    switchDialog.visible = false
    precheckReport.value = null
  } catch (err: any) {
    switchDialog.visible = false
    showResolutionError('切换版本后依赖解析失败，实例保持原版本不变', err)
  } finally {
    switchDialog.saving = false
  }
}

// ------------------------------------------------------------------ 配置
const configItems = ref<ConfigItem[]>([])
const configForm = reactive<Record<string, string>>({})
const configLoading = ref(false)
const configSaving = ref(false)

async function loadConfig() {
  configLoading.value = true
  try {
    const data = await api.get<ConfigItem[]>(`/instances/${id.value}/config`)
    configItems.value = data
    for (const it of data) {
      configForm[it.key] = it.value
    }
  } catch {
    configItems.value = []
  } finally {
    configLoading.value = false
  }
}

async function saveConfig() {
  configSaving.value = true
  try {
    const data = await api.put<ConfigItem[]>(`/instances/${id.value}/config`, { ...configForm })
    configItems.value = data
    for (const it of data) configForm[it.key] = it.value
    precheckReport.value = null
    ElMessage.success('配置已保存并通过校验')
  } finally {
    configSaving.value = false
  }
}

async function resetConfig() {
  try {
    await ElMessageBox.confirm('确定把所有配置项恢复为默认值吗？已覆盖的配置会被清除。', '恢复默认配置', { type: 'warning' })
  } catch {
    return
  }
  const data = await api.post<ConfigItem[]>(`/instances/${id.value}/config/reset`)
  configItems.value = data
  for (const it of data) configForm[it.key] = it.value
  precheckReport.value = null
  ElMessage.success('已恢复默认配置')
}

// ------------------------------------------------------------------ 启动
const precheckLoading = ref(false)
const launchLoading = ref(false)
const recordsLoading = ref(false)
const precheckReport = ref<LaunchPrecheckReport | null>(null)
const records = ref<LaunchRecordVO[]>([])
const selectedRecord = ref<LaunchRecordVO | null>(null)
const shownReport = computed<LaunchPrecheckReport | null>(() => precheckReport.value || selectedRecord.value?.precheck || null)

async function loadRecords(preferId?: number) {
  recordsLoading.value = true
  try {
    const data = await api.get<LaunchRecordVO[]>(`/instances/${id.value}/launch-records`)
    records.value = data
    const targetId = preferId || selectedRecord.value?.id
    selectedRecord.value = data.find((r) => r.id === targetId) || data[0] || null
  } catch {
    records.value = []
  } finally {
    recordsLoading.value = false
  }
}

async function runPrecheck() {
  precheckLoading.value = true
  try {
    const report = await api.post<LaunchPrecheckReport>(`/instances/${id.value}/launch/precheck`)
    precheckReport.value = report
    if (report.status === 'PASS') ElMessage.success('启动预检通过')
    else if (report.status === 'WARN') ElMessage.warning('启动预检通过，但有警告项需要关注')
    else ElMessage.error('启动预检未通过，请查看失败项')
  } finally {
    precheckLoading.value = false
  }
}

async function generateLaunch() {
  launchLoading.value = true
  try {
    const record = await api.post<LaunchRecordVO>(`/instances/${id.value}/launch`)
    precheckReport.value = null
    await loadRecords(record.id)
    await loadLogs()
    selectedRecord.value = record
    if (record.precheckStatus === 'FAIL') {
      ElMessage.warning('启动预检未通过：本次失败已记录，但没有生成可导出的启动方案')
    } else if (record.precheckStatus === 'WARN') {
      ElMessage.success('启动方案已生成（预检有警告项，请留意）')
    } else {
      ElMessage.success('启动方案已生成，可导出 JSON 清单或 Shell 脚本模板')
    }
  } finally {
    launchLoading.value = false
  }
}

function selectRecord(record: LaunchRecordVO) {
  selectedRecord.value = record
  precheckReport.value = null
}

function rowClass({ row }: { row: LaunchRecordVO }) {
  return selectedRecord.value?.id === row.id ? 'selected-row' : ''
}

function statusMeta(status: string) {
  if (status === 'PASS') return { tag: 'success' as const, title: '预检通过', desc: '版本状态、锁定清单、文件哈希与配置均已通过，可生成启动方案。' }
  if (status === 'WARN') return { tag: 'warning' as const, title: '预检通过，但有警告', desc: '可以生成启动方案，但建议先关注下面的警告项（例如版本已弃用）。' }
  return { tag: 'danger' as const, title: '预检未通过', desc: '存在阻塞问题，无法生成可导出的启动方案。请修复下面标记为失败的项目后重试。' }
}

async function exportRecord(record: LaunchRecordVO, format: 'json' | 'sh') {
  try {
    await downloadLaunchExport(record.id, format)
    ElMessage.success(`已导出 ${format.toUpperCase()} 启动方案文件`)
  } catch (e: any) {
    ElMessage.error(e.message || '导出失败')
  }
}

async function copyCommand(text: string) {
  const ok = await copyText(text)
  if (ok) ElMessage.success('启动命令模板已复制')
  else ElMessage.warning('复制失败，请手动选择文本复制')
}

function prettyManifest(obj: any) {
  try {
    return JSON.stringify(obj, null, 2)
  } catch {
    return ''
  }
}

// ------------------------------------------------------------------ 日志诊断
const logs = ref<LogFileVO[]>([])
const logsLoading = ref(false)
const logUploading = ref(false)

async function loadLogs() {
  logsLoading.value = true
  try {
    logs.value = await api.get<LogFileVO[]>(`/instances/${id.value}/logs`)
  } catch {
    logs.value = []
  } finally {
    logsLoading.value = false
  }
}

async function handleLogUpload(options: UploadRequestOptions) {
  const file = options.file as File
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('日志文件不能超过 10MB')
    return
  }
  const lower = file.name.toLowerCase()
  if (!(lower.endsWith('.log') || lower.endsWith('.txt') || lower.endsWith('.gz'))) {
    ElMessage.warning('仅支持 .log、.txt 或 .gz 格式的日志文件')
    return
  }
  logUploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const detail = await api.post<LogDetailVO>(`/instances/${id.value}/logs`, fd, { timeout: 120000 })
    ElMessage.success(`日志 ${detail.file.fileName} 已上传：${detail.file.parseMessage || '解析完成'}`)
    await loadLogs()
    if (detail.issues.length > 0) {
      router.push(`/logs/${detail.file.id}`)
    }
  } finally {
    logUploading.value = false
  }
}

async function deleteLog(row: LogFileVO) {
  try {
    await ElMessageBox.confirm(`确定删除日志「${row.fileName}」吗？原始文件与诊断结果会一并删除。`, '删除日志', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/logs/${row.id}`)
  ElMessage.success('日志已删除')
  await loadLogs()
}

async function downloadLog(row: LogFileVO) {
  try {
    await downloadLogFile(row.id, row.fileName)
    ElMessage.success('已开始下载原始日志')
  } catch (e: any) {
    ElMessage.error(e.message || '下载失败')
  }
}

function logTypeLabel(type: string) {
  if (type === 'PRECHECK') return '平台预检日志'
  if (type === 'USER_UPLOAD') return '用户上传日志'
  return type
}

function parseStatusMeta(status: string) {
  if (status === 'DONE') return { type: 'success' as const, text: '已解析' }
  if (status === 'FAILED') return { type: 'danger' as const, text: '解析失败' }
  return { type: 'info' as const, text: '待解析' }
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/instances' }">我的实例</el-breadcrumb-item>
      <el-breadcrumb-item>{{ instance?.name || '实例工作台' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <template v-if="instance">
      <div class="vp-card head-card">
        <div class="head-left">
          <div class="inst-icon">{{ instance.name.slice(0, 1) }}</div>
          <div class="head-info">
            <div class="head-title">
              <h1>{{ instance.name }}</h1>
              <el-tag :type="lockMeta(instance.lockStatus).type" effect="light" round>{{ lockMeta(instance.lockStatus).text }}</el-tag>
              <el-tag size="small" effect="plain" round>{{ instance.visibility === 'PUBLIC' ? '公开只读' : '私有' }}</el-tag>
            </div>
            <div class="head-sub">
              <span><el-icon><Box /></el-icon> {{ instance.softwareName }}</span>
              <span class="version-pill" @click="isOwner && openSwitchVersion()">v{{ instance.versionNo }}
                <el-tag size="small" effect="plain" round>{{ CHANNEL_LABELS[instance.versionChannel || ''] || instance.versionChannel }}</el-tag>
                <el-icon v-if="isOwner" style="margin-left: 3px"><Switch /></el-icon>
              </span>
              <span v-if="instance.versionStatus && instance.versionStatus !== 'RELEASED'" class="version-warn">版本状态：{{ VERSION_STATUS_LABELS[instance.versionStatus] || instance.versionStatus }}</span>
              <span class="muted">最近更新 {{ formatDate(instance.updatedAt) }}</span>
            </div>
          </div>
        </div>
        <div v-if="isOwner" class="head-actions">
          <el-button round plain @click="openEdit"><el-icon><Edit /></el-icon> 编辑信息</el-button>
          <el-button round plain @click="copyInstance"><el-icon><CopyDocument /></el-icon> 复制实例</el-button>
        </div>
      </div>
      <div v-if="!isOwner" class="readonly-banner">
        <el-icon><View /></el-icon> 你正在以只读方式查看公开实例；只有实例所有者或管理员可以修改配置、调整依赖与生成启动方案。
      </div>
      <div v-if="instance.lockStatus === 'OUTDATED'" class="outdated-banner">
        <el-icon><WarningFilled /></el-icon>
        依赖锁定清单已过期：实例引用的版本或某个依赖版本已被召回/下架，启动预检会失败。
        <el-button v-if="isOwner" size="small" type="danger" plain round @click="refreshLock">立即重新解析</el-button>
      </div>

      <el-tabs v-model="activeTab" class="work-tabs">
        <el-tab-pane label="概览" name="overview">
          <div class="overview-grid">
            <div class="vp-card mini-card">
              <div class="mini-label">软件与版本</div>
              <div class="mini-value">{{ instance.softwareName }} <span>v{{ instance.versionNo }}</span></div>
              <div class="mini-foot">{{ instance.softwareCode }} · {{ CHANNEL_LABELS[instance.versionChannel || ''] || instance.versionChannel }}</div>
            </div>
            <div class="vp-card mini-card">
              <div class="mini-label">锁定依赖</div>
              <div class="mini-value">{{ instance.resolution?.resolved?.length ?? 0 }} <small>个</small></div>
              <div class="mini-foot">其中手动选择 {{ instance.resolution?.resolved?.filter((d) => d.manual).length ?? 0 }} 个 · 可选建议 {{ instance.resolution?.suggestions?.length ?? 0 }} 个</div>
            </div>
            <div class="vp-card mini-card">
              <div class="mini-label">锁定清单哈希</div>
              <div class="mini-value mono hash-val" :title="instance.lockHash">{{ shortHash(instance.lockHash, 20) }}</div>
              <div class="mini-foot">最近锁定 {{ formatDate(instance.lockUpdatedAt) }}</div>
            </div>
            <div class="vp-card mini-card">
              <div class="mini-label">创建时间</div>
              <div class="mini-value date-val">{{ formatDate(instance.createdAt) }}</div>
              <div class="mini-foot">备注：{{ instance.description || '暂无' }}</div>
            </div>
          </div>
          <div class="vp-card block">
            <div class="block-head">
              <h3 class="block-title"><el-icon><Share /></el-icon> 当前依赖锁定清单</h3>
              <div class="head-btns">
                <el-button v-if="isOwner" type="primary" plain round @click="activeTab = 'launch'"><el-icon><VideoPlay /></el-icon> 去启动预检与编排</el-button>
                <el-button v-if="isOwner" round plain @click="activeTab = 'dependencies'">调整依赖</el-button>
              </div>
            </div>
            <ResolutionView v-if="instance.resolution" :result="instance.resolution" show-trace />
            <div v-else class="empty-box">暂无锁定清单</div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="依赖与锁定" name="dependencies">
          <div class="vp-card block">
            <div class="block-head">
              <div>
                <h3 class="block-title" style="margin-bottom: 4px"><el-icon><Share /></el-icon> 依赖解析与锁定</h3>
                <div class="muted" style="font-size: 12.5px">自动解析按“满足全部约束的最高已发布版本”选择；手动选择会作为固定版本约束参与解析，冲突时保持原锁定不变。</div>
              </div>
              <div v-if="isOwner" class="head-btns">
                <el-button round plain :loading="resolving" @click="refreshLock"><el-icon><Refresh /></el-icon> 重新解析</el-button>
                <el-button type="primary" round @click="openAddDependency"><el-icon><Plus /></el-icon> 手动添加依赖</el-button>
              </div>
            </div>
            <ResolutionView v-if="instance.resolution" :result="instance.resolution" show-trace :show-suggestions="false" />
            <div v-else class="empty-box">暂无解析结果</div>
            <div v-if="instance.resolution?.success && instance.resolution.suggestions.length" class="suggest-section">
              <div class="suggest-head">可选依赖建议（未自动安装）</div>
              <div v-for="s in instance.resolution.suggestions" :key="s.packageId" class="suggest-item">
                <div>
                  <span class="mono suggest-coord">{{ s.namespace }}:{{ s.packageName }}</span>
                  <span class="muted"> · 建议版本 v{{ s.version }}（{{ s.versionRange }}，由 {{ s.requiredBy }} 建议）</span>
                </div>
                <el-button v-if="isOwner" size="small" type="primary" plain round @click="adoptSuggestion(s)">采用为手动依赖</el-button>
              </div>
            </div>
            <div v-if="isOwner && instance.resolution?.success && instance.resolution.resolved.length" class="manual-hint">
              <el-icon><InfoFilled /></el-icon>
              手动选择标记为「手动选择」的依赖可移除并恢复自动解析；自动解析出的依赖由版本与传递依赖决定，不能单独移除，可通过切换版本或调整手动约束改变。
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="配置" name="config">
          <div class="vp-card block" v-loading="configLoading">
            <div class="block-head">
              <div>
                <h3 class="block-title" style="margin-bottom: 4px"><el-icon><Setting /></el-icon> 实例配置</h3>
                <div class="muted" style="font-size: 12.5px">配置保存在云端实例记录中，会参与启动预检并写入启动方案；标有「已覆盖」的项区别于默认值。</div>
              </div>
              <div v-if="isOwner" class="head-btns">
                <el-button round plain @click="resetConfig">恢复默认</el-button>
                <el-button type="primary" round :loading="configSaving" @click="saveConfig"><el-icon><Check /></el-icon> 保存配置</el-button>
              </div>
            </div>
            <el-form label-position="top" class="config-form">
              <div class="config-grid">
                <div v-for="item in configItems" :key="item.key" class="config-item">
                  <div class="config-label">
                    {{ item.label }}
                    <el-tag v-if="item.overridden" size="small" type="warning" effect="light" round>已覆盖</el-tag>
                    <span class="default-val">默认：{{ item.defaultValue === '' ? '（空）' : item.defaultValue }}</span>
                  </div>
                  <el-input-number v-if="item.type === 'NUMBER'" :model-value="Number(configForm[item.key] || item.defaultValue || 0)"
                                   :min="item.min ?? undefined" :max="item.max ?? undefined" :disabled="!isOwner" controls-position="right" style="width: 100%"
                                   @update:model-value="(v: number | undefined) => configForm[item.key] = v === undefined || v === null ? '' : String(v)" />
                  <el-switch v-else-if="item.type === 'BOOLEAN'" v-model="configForm[item.key]" active-value="true" inactive-value="false" :disabled="!isOwner"
                             active-text="开启" inactive-text="关闭" />
                  <el-select v-else-if="item.type === 'ENUM'" v-model="configForm[item.key]" :disabled="!isOwner" style="width: 100%">
                    <el-option v-for="opt in item.options || []" :key="opt" :label="opt === 'zh_CN' ? '简体中文 (zh_CN)' : opt === 'en_US' ? 'English (en_US)' : opt" :value="opt" />
                  </el-select>
                  <el-input v-else v-model="configForm[item.key]" :disabled="!isOwner" :placeholder="item.key === 'jvmArgs' ? '例如 -XX:+UseG1GC' : item.key === 'programArgs' ? '例如 --demo' : ''" />
                  <div class="config-desc">{{ item.description }}</div>
                </div>
              </div>
            </el-form>
          </div>
        </el-tab-pane>

        <el-tab-pane label="启动" name="launch">
          <div class="vp-card block">
            <div class="block-head">
              <div>
                <h3 class="block-title" style="margin-bottom: 4px"><el-icon><VideoPlay /></el-icon> 启动预检与启动编排</h3>
                <div class="muted" style="font-size: 12.5px">纯网页平台只负责预检与生成启动方案：不会把文件下载到你的电脑，也不会执行任何本机进程。</div>
              </div>
              <div v-if="isOwner" class="head-btns">
                <el-button round plain :loading="precheckLoading" @click="runPrecheck"><el-icon><Search /></el-icon> 仅预检</el-button>
                <el-button type="primary" round :loading="launchLoading" @click="generateLaunch"><el-icon><VideoPlay /></el-icon> 生成启动方案</el-button>
              </div>
            </div>

            <div v-if="shownReport" class="report-box" :class="shownReport.status.toLowerCase()">
              <div class="report-head">
                <div class="report-title">
                  <el-icon :size="22">
                    <CircleCheckFilled v-if="shownReport.status === 'PASS'" />
                    <WarningFilled v-else-if="shownReport.status === 'WARN'" />
                    <CircleCloseFilled v-else />
                  </el-icon>
                  {{ statusMeta(shownReport.status).title }}
                </div>
                <div class="report-time">生成时间 {{ formatDate(shownReport.generatedAt) }}</div>
              </div>
              <div class="report-desc">{{ statusMeta(shownReport.status).desc }}</div>
              <div class="check-list">
                <div v-for="(item, idx) in shownReport.items" :key="idx" class="check-item" :class="item.level.toLowerCase()">
                  <div class="check-icon">
                    <el-icon v-if="item.level === 'PASS'"><CircleCheckFilled /></el-icon>
                    <el-icon v-else-if="item.level === 'WARN'"><WarningFilled /></el-icon>
                    <el-icon v-else><CircleCloseFilled /></el-icon>
                  </div>
                  <div class="check-body">
                    <div class="check-title">{{ item.title }} <span class="check-code">{{ item.code }}</span></div>
                    <div class="check-detail">{{ item.detail }}</div>
                  </div>
                </div>
              </div>
            </div>
            <div v-else class="no-report">
              <el-icon :size="28"><VideoPlay /></el-icon>
              <div>还没有预检结果。点击「仅预检」查看检查项，或直接「生成启动方案」。</div>
            </div>

            <div v-if="selectedRecord && selectedRecord.precheckStatus !== 'FAIL'" class="plan-card">
              <div class="plan-head">
                <div>
                  <b><el-icon><Document /></el-icon> 启动方案 #{{ selectedRecord.id }}</b>
                  <span class="muted" style="font-size: 12.5px; margin-left: 10px">生成于 {{ formatDate(selectedRecord.createdAt) }} · 依赖清单哈希 {{ shortHash(selectedRecord.manifestHash, 16) }}</span>
                </div>
                <div v-if="isOwner" class="head-btns">
                  <el-button round size="small" @click="exportRecord(selectedRecord, 'json')"><el-icon><Download /></el-icon> 导出 JSON 清单</el-button>
                  <el-button round size="small" @click="exportRecord(selectedRecord, 'sh')"><el-icon><Download /></el-icon> 导出 Shell 模板</el-button>
                </div>
              </div>
              <div class="plan-tip">
                <el-icon><InfoFilled /></el-icon>
                下面的命令是供外部启动器或本机工具参考的模板（${INSTANCE_DIR} 为占位符）；平台不会执行它。导出文件同样只是清单与模板，不含实际程序运行能力。
              </div>
              <div class="cmd-label">参考启动命令模板
                <el-button v-if="selectedRecord.commandText" link type="primary" @click="copyCommand(selectedRecord.commandText || '')"><el-icon><CopyDocument /></el-icon> 复制命令</el-button>
              </div>
              <pre class="code-block cmd-block">{{ selectedRecord.commandText }}</pre>
              <el-collapse class="manifest-collapse">
                <el-collapse-item :title="`查看启动清单 JSON（${selectedRecord.manifest?.files?.length || 0} 个文件，${selectedRecord.manifest?.classpathOrder?.length || 0} 项类路径）`" name="manifest">
                  <pre class="code-block">{{ prettyManifest(selectedRecord.manifest) }}</pre>
                </el-collapse-item>
              </el-collapse>
            </div>
            <div v-else-if="selectedRecord && selectedRecord.precheckStatus === 'FAIL'" class="fail-plan-tip">
              <el-icon><CircleCloseFilled /></el-icon> 本次启动预检未通过，没有生成启动清单与参考命令，也无法导出。请根据上方失败项修复后重新生成。
            </div>
          </div>

          <div class="vp-card block" style="margin-top: 18px">
            <div class="block-head">
              <h3 class="block-title" style="margin: 0"><el-icon><Clock /></el-icon> 启动记录 <span class="count-pill">{{ records.length }}</span></h3>
              <el-button round plain size="small" :loading="recordsLoading" @click="loadRecords()"><el-icon><Refresh /></el-icon> 刷新</el-button>
            </div>
            <el-table :data="records" v-loading="recordsLoading" empty-text="还没有生成过启动方案" :row-class-name="rowClass">
              <el-table-column label="#" width="70">
                <template #default="{ row }"><b>#{{ row.id }}</b></template>
              </el-table-column>
              <el-table-column label="生成时间" width="180">
                <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
              </el-table-column>
              <el-table-column label="预检状态" width="150">
                <template #default="{ row }">
                  <el-tag :type="statusMeta(row.precheckStatus).tag" effect="light" round>{{ statusMeta(row.precheckStatus).title }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="清单哈希" min-width="180">
                <template #default="{ row }"><span class="mono muted">{{ shortHash(row.manifestHash, 20) }}</span></template>
              </el-table-column>
              <el-table-column label="操作" width="290" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="selectRecord(row)">查看</el-button>
                  <el-button link type="primary" :disabled="!isOwner || row.precheckStatus === 'FAIL' || !row.commandText" @click="exportRecord(row, 'json')">导出 JSON</el-button>
                  <el-button link type="primary" :disabled="!isOwner || row.precheckStatus === 'FAIL' || !row.commandText" @click="exportRecord(row, 'sh')">导出 SH</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
        <el-tab-pane v-if="isOwner" label="日志" name="logs">
          <div class="vp-card block">
            <div class="block-head">
              <div>
                <h3 class="block-title" style="margin-bottom: 4px"><el-icon><Document /></el-icon> 日志与诊断</h3>
                <div class="muted" style="font-size: 12.5px">
                  每次生成启动方案会自动记录一份平台预检日志；也可以上传外部启动器日志（.log / .txt / .gz，≤10MB），平台用规则引擎逐行定位问题并给出修复建议。
                </div>
              </div>
              <div class="head-btns">
                <el-button round plain :loading="logsLoading" @click="loadLogs"><el-icon><Refresh /></el-icon> 刷新</el-button>
                <el-upload :show-file-list="false" :http-request="handleLogUpload" accept=".log,.txt,.gz" :disabled="logUploading">
                  <el-button type="primary" round :loading="logUploading"><el-icon><Upload /></el-icon> 上传日志诊断</el-button>
                </el-upload>
              </div>
            </div>
            <el-table :data="logs" v-loading="logsLoading" empty-text="还没有日志：上传一份启动日志，或先生成一次启动方案">
              <el-table-column label="#" width="66">
                <template #default="{ row }"><b>#{{ row.id }}</b></template>
              </el-table-column>
              <el-table-column label="类型" width="128">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.logType === 'PRECHECK' ? 'primary' : 'info'" effect="light" round>{{ logTypeLabel(row.logType) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="文件名" min-width="230">
                <template #default="{ row }"><span class="log-name">{{ row.fileName }}</span></template>
              </el-table-column>
              <el-table-column label="大小" width="92">
                <template #default="{ row }">{{ formatBytes(row.size) }}</template>
              </el-table-column>
              <el-table-column label="解析结果" min-width="220">
                <template #default="{ row }">
                  <div class="log-result">
                    <el-tag :type="parseStatusMeta(row.parseStatus).type" size="small" effect="light">{{ parseStatusMeta(row.parseStatus).text }}</el-tag>
                    <span v-if="row.parseStatus === 'DONE' && row.issueCount > 0" class="issue-counts">
                      <b class="err">{{ row.errorCount }} 错误</b>
                      <b class="warn">{{ row.warnCount }} 警告</b>
                    </span>
                    <span v-if="row.parseStatus === 'DONE' && row.issueCount === 0" class="all-good"><el-icon><CircleCheck /></el-icon> 未发现明显问题</span>
                    <span v-if="row.parseStatus === 'FAILED'" class="muted" style="font-size: 12px">{{ row.parseMessage }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="时间" width="170">
                <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="200" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="router.push(`/logs/${row.id}`)">查看诊断</el-button>
                  <el-button link type="primary" @click="downloadLog(row)">下载</el-button>
                  <el-button link type="danger" @click="deleteLog(row)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
            <div class="log-tip">
              <el-icon><InfoFilled /></el-icon>
              内置规则覆盖：Java 版本不匹配、缺少依赖或主类、内存不足、依赖/插件冲突、文件缺失或校验不一致、配置或启动参数错误、端口占用等；日志仅实例所有者与管理员可读，默认保留 30 天。
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>

      <el-dialog v-model="editDialog.visible" title="编辑实例信息" width="500px">
        <el-form label-position="top">
          <el-form-item label="实例名称" required><el-input v-model="editForm.name" maxlength="128" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="500" /></el-form-item>
          <el-form-item label="可见性">
            <el-radio-group v-model="editForm.visibility">
              <el-radio value="PRIVATE">仅自己可见</el-radio>
              <el-radio value="PUBLIC">公开只读</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="editDialog.visible = false">取消</el-button>
          <el-button type="primary" :loading="editDialog.saving" @click="saveEdit">保存</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="depDialog.visible" title="手动添加/覆盖依赖" width="540px">
        <el-alert type="info" :closable="false" show-icon style="margin-bottom: 16px"
                  title="手动选择的依赖会作为固定版本约束参与解析；若与现有依赖冲突，平台会给出原因并保持原锁定清单不变。" />
        <el-form label-position="top">
          <el-form-item label="依赖包" required>
            <el-select v-model="depDialog.packageId" filterable placeholder="搜索并选择依赖包" style="width: 100%" @change="onManualPackageChange">
              <el-option v-for="p in manualPackages" :key="p.id" :label="`${p.namespace}:${p.name} · ${p.displayName || ''}`" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="依赖版本" required>
            <el-select v-model="depDialog.versionId" filterable placeholder="选择依赖版本" style="width: 100%" :disabled="!depDialog.packageId"
                       :loading="manualVersionsLoading">
              <el-option v-for="v in (depDialog.packageId ? manualVersions[depDialog.packageId] || [] : [])" :key="v.id"
                         :label="`v${v.version}${v.status === 'DEPRECATED' ? '（已弃用）' : ''}`" :value="v.id" />
            </el-select>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="depDialog.visible = false">取消</el-button>
          <el-button type="primary" :loading="depDialog.saving" @click="submitAddDependency">确定并重新解析</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="switchDialog.visible" title="切换实例版本" width="560px">
        <el-alert type="warning" :closable="false" show-icon style="margin-bottom: 14px"
                  title="切换版本后会按目标版本重新解析依赖并刷新锁定清单；手动选择的依赖会保留并重新校验，若解析失败则保持原版本不变。" />
        <div v-loading="switchDialog.loading" class="switch-list">
          <label v-for="v in switchVersions" :key="v.id" class="switch-item" :class="{ active: switchDialog.versionId === v.id }">
            <input type="radio" name="switch-version" :value="v.id" :checked="switchDialog.versionId === v.id" @change="switchDialog.versionId = v.id" />
            <div>
              <b>v{{ v.versionNo }}</b>
              <el-tag size="small" :type="v.channel === 'STABLE' ? 'success' : v.channel === 'BETA' ? 'warning' : 'info'" effect="light" round style="margin-left: 6px">{{ CHANNEL_LABELS[v.channel] }}</el-tag>
              <el-tag v-if="v.status === 'DEPRECATED'" size="small" type="warning" effect="plain" round style="margin-left: 4px">已弃用</el-tag>
              <span v-if="v.id === instance.versionId" class="muted" style="font-size: 12px; margin-left: 8px">当前版本</span>
              <div class="muted switch-note">{{ (v.releaseNotes || '').replace(/[#*`>\-]/g, '').replace(/\s+/g, ' ').slice(0, 100) }}</div>
            </div>
          </label>
          <div v-if="switchVersions.length === 0 && !switchDialog.loading" class="muted" style="font-size: 13px">该软件没有其他可切换的已发布版本</div>
        </div>
        <template #footer>
          <el-button @click="switchDialog.visible = false">取消</el-button>
          <el-button type="primary" :loading="switchDialog.saving" :disabled="!switchDialog.versionId" @click="submitSwitchVersion">切换并重新解析</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="resolutionError.visible" :title="resolutionError.title" width="680px">
        <ResolutionView v-if="resolutionError.result" :result="resolutionError.result" show-trace />
        <template #footer>
          <el-button type="primary" @click="resolutionError.visible = false">知道了</el-button>
        </template>
      </el-dialog>
    </template>
    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="实例不存在、已删除或你无权查看">
        <el-button type="primary" @click="router.push('/instances')">返回我的实例</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.crumb { margin-bottom: 16px; }
.head-card {
  padding: 20px 24px; display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; margin-bottom: 14px;
  background: radial-gradient(480px 200px at 96% 0%, rgba(31, 111, 235, 0.1), transparent 70%), #fff;
}
.head-left { display: flex; align-items: center; gap: 14px; min-width: 0; }
.inst-icon {
  width: 56px; height: 56px; border-radius: 15px; flex-shrink: 0; color: #fff; font-weight: 800; font-size: 23px;
  background: linear-gradient(135deg, #0d1b2f, #1f6feb); display: flex; align-items: center; justify-content: center;
  box-shadow: 0 10px 22px rgba(16, 33, 58, 0.22);
}
.head-info { min-width: 0; }
.head-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.head-title h1 { margin: 0 4px 0 0; font-size: 22px; letter-spacing: 0.3px; }
.head-sub { display: flex; align-items: center; flex-wrap: wrap; gap: 14px; margin-top: 7px; font-size: 12.8px; color: #5b6d86; }
.head-sub span { display: inline-flex; align-items: center; gap: 4px; }
.version-pill { background: #eef4ff; color: #2458aa !important; border-radius: 999px; padding: 2px 10px; font-weight: 700; cursor: pointer; }
.version-pill:hover { background: #e0ecff; }
.version-warn { color: #b05e00; }
.head-actions, .head-btns { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.head-actions .el-button + .el-button, .head-btns .el-button + .el-button { margin-left: 0; }
.readonly-banner, .outdated-banner { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; border-radius: 11px; padding: 11px 15px; font-size: 13px; margin-bottom: 14px; }
.readonly-banner { background: #eef5ff; color: #2b58a6; border: 1px solid #d3e3ff; }
.outdated-banner { background: #fff3f3; color: #a92c2c; border: 1px solid #ffd1d1; }
.work-tabs { margin-top: 4px; }
.work-tabs :deep(.el-tabs__header) { margin-bottom: 16px; }
.work-tabs :deep(.el-tabs__item) { font-size: 14.5px; height: 40px; }
.overview-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; margin-bottom: 18px; }
.mini-card { padding: 18px 20px; }
.mini-label { font-size: 12px; color: var(--vp-muted); margin-bottom: 8px; }
.mini-value { font-size: 20px; font-weight: 800; color: #0f2744; margin-bottom: 6px; }
.mini-value span { color: var(--vp-primary); }
.mini-value small { font-size: 13px; font-weight: 500; color: var(--vp-muted); }
.hash-val { font-size: 15px; font-weight: 600; padding-top: 3px; }
.date-val { font-size: 16px; padding-top: 2px; }
.mini-foot { font-size: 12px; color: #7b8da5; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.block { padding: 22px 24px; }
.block-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 14px; flex-wrap: wrap; margin-bottom: 16px; }
.block-title { display: flex; align-items: center; gap: 8px; margin: 0 0 4px; font-size: 16px; }
.block-title .el-icon { color: var(--vp-primary); }
.count-pill { background: #eef4ff; color: var(--vp-primary); border-radius: 999px; font-size: 12px; padding: 1px 9px; font-weight: 600; }
.suggest-section { margin-top: 16px; background: #f7fbff; border: 1px dashed #c9dcf5; border-radius: 11px; padding: 12px 15px; }
.suggest-head { font-size: 13px; font-weight: 700; color: #2b4e7c; margin-bottom: 8px; }
.suggest-item { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; padding: 6px 0; font-size: 12.8px; }
.suggest-coord { font-weight: 700; color: #1b385c; }
.manual-hint { margin-top: 14px; display: flex; align-items: flex-start; gap: 7px; font-size: 12.5px; color: #6b7e96; line-height: 1.7; background: #f8fafd; border-radius: 10px; padding: 10px 13px; }
.config-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 18px 22px; }
.config-item { background: #fbfdff; border: 1px solid #edf2f8; border-radius: 12px; padding: 14px 16px; }
.config-label { display: flex; align-items: center; gap: 7px; font-size: 13.8px; font-weight: 700; color: #24344d; margin-bottom: 9px; flex-wrap: wrap; }
.default-val { font-size: 11.5px; font-weight: 400; color: #8a9ab0; margin-left: auto; }
.config-desc { font-size: 12px; color: #7a8da6; line-height: 1.65; margin-top: 8px; }
.report-box { border-radius: 14px; padding: 18px 20px; margin-bottom: 18px; border: 1px solid #d9e6fb; background: #f7fbff; }
.report-box.pass { background: #f2fbf7; border-color: #bfead8; }
.report-box.warn { background: #fffaf0; border-color: #ffe0b0; }
.report-box.fail { background: #fff5f5; border-color: #ffcccc; }
.report-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.report-title { display: flex; align-items: center; gap: 8px; font-size: 17px; font-weight: 800; }
.report-box.pass .report-title { color: #0c7a5c; }
.report-box.warn .report-title { color: #96600a; }
.report-box.fail .report-title { color: #b42323; }
.report-time { font-size: 12px; color: var(--vp-muted); }
.report-desc { font-size: 13px; color: #566a84; margin: 7px 0 14px; line-height: 1.7; }
.check-list { display: grid; gap: 8px; }
.check-item { display: flex; gap: 10px; padding: 10px 12px; background: #fff; border-radius: 10px; border: 1px solid #e9f0f8; }
.check-icon { font-size: 17px; padding-top: 1px; }
.check-item.pass .check-icon { color: #13a37f; }
.check-item.warn .check-icon { color: #e08c16; }
.check-item.error .check-icon { color: #d64545; }
.check-title { font-size: 13.5px; font-weight: 700; color: #24344d; }
.check-code { font-family: "Cascadia Code", Consolas, monospace; font-size: 10.5px; font-weight: 500; color: #93a4ba; margin-left: 5px; }
.check-detail { font-size: 12.6px; color: #60738d; line-height: 1.65; margin-top: 2px; word-break: break-word; }
.no-report { background: #f8fafd; border: 1px dashed #cfdbeb; border-radius: 12px; padding: 28px 20px; text-align: center; color: #6b7e96; font-size: 13.5px; display: flex; flex-direction: column; align-items: center; gap: 8px; }
.plan-card { border: 1px solid var(--vp-border); border-radius: 13px; padding: 18px 20px; background: #fff; margin-bottom: 4px; }
.plan-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.plan-head b { font-size: 15px; display: inline-flex; align-items: center; gap: 6px; }
.plan-tip { display: flex; gap: 7px; align-items: flex-start; background: #fff9ec; border: 1px solid #ffe4b7; color: #8a5b0f; border-radius: 9px; padding: 9px 12px; font-size: 12.5px; line-height: 1.7; margin-bottom: 12px; }
.cmd-label { display: flex; justify-content: space-between; align-items: center; font-size: 12.8px; font-weight: 700; color: #33445e; margin-bottom: 6px; }
.cmd-block { margin: 0 0 10px; max-height: 230px; }
.manifest-collapse { border-top: none; border-bottom: none; }
.manifest-collapse :deep(.el-collapse-item__header) { border-bottom: none; height: 38px; font-size: 13px; color: #476085; }
.manifest-collapse :deep(.el-collapse-item__wrap) { border-bottom: none; }
.manifest-collapse .code-block { max-height: 360px; margin: 0; }
.fail-plan-tip { display: flex; align-items: center; gap: 8px; background: #fff5f5; border: 1px solid #ffd1d1; color: #a92c2c; border-radius: 11px; padding: 13px 15px; font-size: 13px; line-height: 1.7; }
.switch-list { display: grid; gap: 9px; max-height: 360px; overflow: auto; }
.switch-item { display: flex; gap: 10px; align-items: flex-start; padding: 11px 13px; border: 1.5px solid var(--vp-border); border-radius: 11px; cursor: pointer; }
.switch-item:hover { border-color: #b7d0ff; }
.switch-item.active { border-color: var(--vp-primary); background: #f2f7ff; }
.switch-item input { margin-top: 4px; accent-color: var(--vp-primary); }
.switch-note { font-size: 12px; margin-top: 4px; line-height: 1.6; }
:deep(.selected-row) { background: #f0f6ff !important; }
.log-name { font-size: 13px; font-weight: 600; color: #1b3352; word-break: break-all; }
.log-result { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.issue-counts { display: inline-flex; gap: 8px; font-size: 12px; }
.issue-counts .err { color: #c73a3a; }
.issue-counts .warn { color: #c9810f; }
.all-good { display: inline-flex; align-items: center; gap: 4px; color: #0e8a6b; font-size: 12.5px; }
.log-tip { margin-top: 14px; display: flex; align-items: flex-start; gap: 7px; background: #f8fafd; border-radius: 10px; padding: 10px 13px; color: #6b7e96; font-size: 12.5px; line-height: 1.7; }
</style>
