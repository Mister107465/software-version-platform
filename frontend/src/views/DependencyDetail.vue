<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  DEP_CATEGORY_LABELS, VERSION_STATUS_LABELS,
  type DepFile, type DepPackageDetail, type DepVersion, type DepVersionDetail
} from '@/types'
import { formatBytes, formatDate } from '@/utils/format'
import { copyText, downloadByTicket } from '@/utils/download'

const route = useRoute()
const router = useRouter()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const detail = ref<DepPackageDetail | null>(null)
const selectedId = ref<number | null>(null)
const versionDetail = ref<DepVersionDetail | null>(null)
const loadingVersion = ref(false)
const downloadingId = ref<number | null>(null)

async function loadPackage() {
  loading.value = true
  try {
    detail.value = await api.get<DepPackageDetail>(`/dep-packages/${id.value}`)
    if (detail.value.versions.length > 0) {
      selectedId.value = detail.value.versions[0].id
      await loadVersion(detail.value.versions[0].id)
    } else {
      selectedId.value = null
      versionDetail.value = null
    }
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

async function loadVersion(versionId: number) {
  selectedId.value = versionId
  loadingVersion.value = true
  try {
    versionDetail.value = await api.get<DepVersionDetail>(`/dep-versions/${versionId}`)
  } catch {
    versionDetail.value = null
  } finally {
    loadingVersion.value = false
  }
}

watch(id, loadPackage, { immediate: true })

function statusTag(status: string) {
  if (status === 'RELEASED') return 'success'
  if (status === 'DEPRECATED') return 'warning'
  return 'info'
}

async function download(file: DepFile) {
  downloadingId.value = file.id
  try {
    const ticket = await downloadByTicket('DEP_FILE', file.id)
    ElMessage.success(`已开始下载 ${ticket.fileName}（${formatBytes(ticket.size)}）`)
  } catch {
    // 拦截器已提示
  } finally {
    downloadingId.value = null
  }
}

async function copyHash(text: string, label: string) {
  const ok = await copyText(text)
  if (ok) ElMessage.success(`${label} 已复制`)
  else ElMessage.warning('复制失败')
}

function pick(version: DepVersion) {
  if (selectedId.value !== version.id) loadVersion(version.id)
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/dependencies' }">依赖库</el-breadcrumb-item>
      <el-breadcrumb-item>{{ detail ? `${detail.pkg.namespace}:${detail.pkg.name}` : '依赖详情' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <template v-if="detail">
      <div class="vp-card head-card">
        <div class="pkg-icon"><el-icon :size="32"><Box /></el-icon></div>
        <div class="head-main">
          <div class="title-line">
            <h1>{{ detail.pkg.namespace }}:{{ detail.pkg.name }}</h1>
            <el-tag size="small" effect="light" round>{{ DEP_CATEGORY_LABELS[detail.pkg.category] || detail.pkg.category }}</el-tag>
          </div>
          <div class="display-name">{{ detail.pkg.displayName }}</div>
          <p class="desc">{{ detail.pkg.description || '暂无描述' }}</p>
          <div class="meta-links">
            <span v-if="detail.pkg.license"><el-icon><Medal /></el-icon> 许可证：{{ detail.pkg.license }}</span>
            <a v-if="detail.pkg.homepage" :href="detail.pkg.homepage" target="_blank" rel="noopener noreferrer" @click.stop>
              <el-icon><Link /></el-icon> 项目主页
            </a>
          </div>
        </div>
      </div>

      <div class="dep-layout">
        <div class="vp-card versions-panel">
          <h3 class="panel-title">版本 <span class="count-pill">{{ detail.versions.length }}</span></h3>
          <div v-if="detail.versions.length === 0" class="empty-box">暂无可下载版本</div>
          <div v-for="v in detail.versions" :key="v.id" class="ver-item" :class="{ active: selectedId === v.id }" @click="pick(v)">
            <div class="ver-top">
              <b>v{{ v.version }}</b>
              <el-tag size="small" :type="statusTag(v.status)" effect="light" round>{{ VERSION_STATUS_LABELS[v.status] || v.status }}</el-tag>
            </div>
            <div class="ver-date">发布于 {{ formatDate(v.publishedAt) }}</div>
            <div class="ver-note">{{ v.releaseNotes || '暂无版本说明' }}</div>
          </div>
        </div>

        <div v-loading="loadingVersion" class="version-panel">
          <template v-if="versionDetail">
            <div class="vp-card block">
              <div class="ver-head">
                <div>
                  <h2>v{{ versionDetail.version.version }}</h2>
                  <div class="muted" style="font-size: 12.5px">
                    发布于 {{ formatDate(versionDetail.version.publishedAt) }} · 下载次数 {{ versionDetail.downloadCount }}
                  </div>
                </div>
                <el-tag :type="statusTag(versionDetail.version.status)" effect="light" round>{{ VERSION_STATUS_LABELS[versionDetail.version.status] }}</el-tag>
              </div>
              <div v-if="versionDetail.version.status === 'DEPRECATED'" class="deprecated-tip">
                该依赖版本已弃用，仍可下载，但新实例解析时不会选择它。
              </div>
              <h4 class="sub-title">版本说明</h4>
              <MarkdownView :content="versionDetail.version.releaseNotes" />
            </div>

            <div class="vp-card block">
              <h3 class="block-title"><el-icon><FolderOpened /></el-icon> 制品文件 <span class="count-pill">{{ versionDetail.files.length }}</span></h3>
              <div v-if="versionDetail.files.length === 0" class="empty-box">该版本暂无文件</div>
              <div v-for="f in versionDetail.files" :key="f.id" class="file-card">
                <div class="file-top">
                  <div class="file-name">
                    <span class="file-icon">DEP</span>
                    <div>
                      <b>{{ f.fileName }}</b>
                      <div class="file-sub">{{ formatBytes(f.size) }} · {{ f.contentType || 'application/octet-stream' }}</div>
                    </div>
                  </div>
                  <el-button type="primary" :loading="downloadingId === f.id" @click="download(f)">
                    <el-icon class="el-icon--left"><Download /></el-icon> 下载
                  </el-button>
                </div>
                <div class="hash-list">
                  <div class="hash-item" @click="copyHash(f.sha256, 'SHA-256')">
                    <span class="hash-label">SHA-256</span><span class="mono">{{ f.sha256 }}</span>
                  </div>
                  <div class="hash-item" @click="copyHash(f.sha1, 'SHA-1')">
                    <span class="hash-label">SHA-1</span><span class="mono">{{ f.sha1 }}</span>
                  </div>
                  <div class="hash-item" @click="copyHash(f.md5, 'MD5')">
                    <span class="hash-label">MD5</span><span class="mono">{{ f.md5 }}</span>
                  </div>
                </div>
              </div>
            </div>

            <div class="vp-card block">
              <h3 class="block-title"><el-icon><Share /></el-icon> 传递依赖 <span class="count-pill">{{ versionDetail.dependencies.length }}</span></h3>
              <div v-if="versionDetail.dependencies.length === 0" class="empty-box">该依赖版本没有声明传递依赖</div>
              <el-table v-else :data="versionDetail.dependencies">
                <el-table-column label="依赖包" min-width="220">
                  <template #default="{ row }">
                    <router-link :to="`/dependencies/${row.targetPackageId}`" class="dep-link">
                      <span class="mono" style="color: var(--vp-primary); font-weight: 600">{{ row.namespace }}:{{ row.packageName }}</span>
                      <span class="muted" style="font-size: 12px">{{ row.displayName }}</span>
                    </router-link>
                  </template>
                </el-table-column>
                <el-table-column label="版本约束" min-width="160">
                  <template #default="{ row }">
                    <span v-if="row.targetVersion" class="mono">={{ row.targetVersion }}</span>
                    <span v-else class="mono range-chip">{{ row.versionRange }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="类型" width="90" align="center">
                  <template #default="{ row }">
                    <el-tag :type="row.required ? 'danger' : 'info'" effect="light" size="small" round>{{ row.required ? '必选' : '可选' }}</el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </template>
          <div v-else class="vp-card empty-box">选择左侧版本查看详情</div>
        </div>
      </div>
    </template>
    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="依赖包不存在或已归档">
        <el-button type="primary" @click="router.push('/dependencies')">返回依赖库</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.crumb { margin-bottom: 16px; }
.head-card {
  padding: 26px 30px;
  display: flex;
  gap: 20px;
  align-items: flex-start;
  margin-bottom: 18px;
  background:
    radial-gradient(520px 220px at 96% 0%, rgba(19, 184, 166, 0.12), transparent 70%),
    #fff;
}
.pkg-icon {
  width: 68px;
  height: 68px;
  border-radius: 18px;
  background: linear-gradient(135deg, #0e9f8e, #13b8a6);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 14px 28px rgba(14, 159, 142, 0.26);
}
.head-main { flex: 1; min-width: 0; }
.title-line {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.title-line h1 {
  margin: 0;
  font-size: 24px;
  word-break: break-all;
}
.display-name {
  color: #40536e;
  font-size: 14.5px;
  margin: 4px 0 8px;
  font-weight: 600;
}
.desc {
  margin: 0 0 10px;
  color: #566a84;
  font-size: 13.8px;
  line-height: 1.75;
}
.meta-links {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
  color: var(--vp-muted);
  font-size: 12.5px;
}
.meta-links span, .meta-links a {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.meta-links a { color: var(--vp-primary); }
.dep-layout {
  display: grid;
  grid-template-columns: 290px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}
.versions-panel {
  padding: 18px 14px;
  position: sticky;
  top: 90px;
}
.panel-title {
  margin: 2px 8px 12px;
  font-size: 15px;
  display: flex;
  align-items: center;
  gap: 7px;
}
.count-pill {
  background: #eef4ff;
  color: var(--vp-primary);
  border-radius: 999px;
  font-size: 12px;
  padding: 1px 9px;
  font-weight: 600;
}
.ver-item {
  padding: 12px 12px 11px;
  border-radius: 11px;
  cursor: pointer;
  border: 1px solid transparent;
  transition: all 0.15s ease;
  margin-bottom: 6px;
}
.ver-item:hover {
  background: #f6f9fd;
}
.ver-item.active {
  background: #eef5ff;
  border-color: #c9ddff;
}
.ver-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.ver-top b {
  font-size: 15px;
}
.ver-date {
  font-size: 11.5px;
  color: var(--vp-muted);
  margin: 5px 0 6px;
}
.ver-note {
  font-size: 12px;
  color: #5b6d86;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.version-panel {
  display: grid;
  gap: 18px;
  min-width: 0;
}
.version-panel > .vp-card {
  margin: 0;
}
.block {
  padding: 22px 24px;
}
.ver-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 12px;
}
.ver-head h2 {
  margin: 0 0 4px;
  font-size: 22px;
}
.deprecated-tip {
  background: #fff7e8;
  border: 1px solid #ffe1b3;
  color: #9a5b09;
  border-radius: 9px;
  padding: 9px 12px;
  font-size: 12.8px;
  margin-bottom: 12px;
}
.sub-title {
  margin: 18px 0 6px;
  font-size: 13.5px;
  color: #33445e;
}
.block-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 16px;
  font-size: 16px;
}
.block-title .el-icon { color: var(--vp-primary); }
.file-card {
  border: 1px solid var(--vp-border);
  border-radius: 12px;
  padding: 16px;
  background: #fbfdff;
  margin-bottom: 12px;
}
.file-card:last-child { margin-bottom: 0; }
.file-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.file-name {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.file-icon {
  width: 44px;
  height: 44px;
  border-radius: 11px;
  background: linear-gradient(135deg, #0e9f8e, #13b8a6);
  color: #fff;
  font-weight: 800;
  font-size: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.file-name b { word-break: break-all; font-size: 14px; }
.file-sub { color: var(--vp-muted); font-size: 12px; margin-top: 4px; }
.hash-list { display: grid; gap: 6px; }
.hash-item {
  display: flex;
  gap: 10px;
  align-items: center;
  background: #fff;
  border: 1px solid #e8eef6;
  border-radius: 8px;
  padding: 7px 10px;
  cursor: pointer;
  font-size: 11.8px;
  color: #2a3f5c;
  word-break: break-all;
}
.hash-item:hover { border-color: #b8d1ff; }
.hash-label {
  width: 62px;
  flex-shrink: 0;
  font-weight: 700;
  font-size: 11.5px;
  color: #5c7290;
}
.dep-link {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.range-chip {
  background: #eef4ff;
  color: #2654a8;
  border-radius: 6px;
  padding: 3px 8px;
}
@media (max-width: 900px) {
  .dep-layout {
    grid-template-columns: 1fr;
  }
  .versions-panel {
    position: static;
  }
}
</style>
