<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  CHANNEL_LABELS, VERSION_STATUS_LABELS, type VersionDetail, type VersionFile
} from '@/types'
import { formatBytes, formatDate, shortHash } from '@/utils/format'
import { copyText, downloadByTicket } from '@/utils/download'

const route = useRoute()
const router = useRouter()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const detail = ref<VersionDetail | null>(null)
const downloadingId = ref<number | null>(null)

async function load() {
  loading.value = true
  try {
    detail.value = await api.get<VersionDetail>(`/versions/${id.value}`)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

watch(id, load, { immediate: true })

async function download(file: VersionFile) {
  downloadingId.value = file.id
  try {
    const ticket = await downloadByTicket('VERSION_FILE', file.id)
    ElMessage.success(`已开始下载 ${ticket.fileName}（${formatBytes(ticket.size)}）`)
    setTimeout(() => { load() }, 1200)
  } catch {
    // 拦截器已提示
  } finally {
    downloadingId.value = null
  }
}

async function copyHash(text: string, label: string) {
  const ok = await copyText(text)
  if (ok) ElMessage.success(`${label} 已复制`)
  else ElMessage.warning('复制失败，请手动选择文本复制')
}

function statusTag(status: string) {
  if (status === 'RELEASED') return 'success'
  if (status === 'DEPRECATED') return 'warning'
  return 'info'
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/softwares' }">软件版本</el-breadcrumb-item>
      <el-breadcrumb-item v-if="detail" :to="{ path: `/softwares/${detail.software.id}` }">{{ detail.software.name }}</el-breadcrumb-item>
      <el-breadcrumb-item>{{ detail ? 'v' + detail.version.versionNo : '版本详情' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <template v-if="detail">
      <div class="vp-card head-card">
        <div class="head-left">
          <div class="ver-badges">
            <el-tag :type="detail.version.channel === 'STABLE' ? 'success' : detail.version.channel === 'BETA' ? 'warning' : 'info'" effect="light" round>
              {{ CHANNEL_LABELS[detail.version.channel] || detail.version.channel }}
            </el-tag>
            <el-tag :type="statusTag(detail.version.status)" effect="plain" round>{{ VERSION_STATUS_LABELS[detail.version.status] || detail.version.status }}</el-tag>
          </div>
          <h1>{{ detail.software.name }} <span>v{{ detail.version.versionNo }}</span></h1>
          <div class="meta-line">
            <span><el-icon><Calendar /></el-icon> 发布日期：{{ detail.version.releaseDate || '-' }}</span>
            <span><el-icon><Timer /></el-icon> 上线时间：{{ formatDate(detail.version.publishedAt) }}</span>
            <span><el-icon><Download /></el-icon> 下载次数：{{ detail.downloadCount }}</span>
          </div>
        </div>
        <el-button round @click="router.push(`/softwares/${detail.software.id}`)">查看软件全部版本</el-button>
      </div>

      <el-alert v-if="detail.version.status === 'DEPRECATED'" type="warning" :closable="false" show-icon class="mb-16"
                title="该版本已被弃用：仍可下载，但不建议用于新实例，请优先选择最新稳定版。" />

      <div class="detail-grid">
        <div class="main-col">
          <div class="vp-card block">
            <h3 class="block-title"><el-icon><Document /></el-icon> 更新日志</h3>
            <MarkdownView :content="detail.version.releaseNotes" />
          </div>

          <div class="vp-card block">
            <h3 class="block-title"><el-icon><FolderOpened /></el-icon> 版本文件 <span class="count-pill">{{ detail.files.length }}</span></h3>
            <div v-if="detail.files.length === 0" class="empty-box">该版本暂无制品文件</div>
            <div v-for="f in detail.files" :key="f.id" class="file-card">
              <div class="file-top">
                <div class="file-name">
                  <span class="file-icon">JAR</span>
                  <div>
                    <b>{{ f.fileName }}</b>
                    <div class="file-sub">
                      {{ formatBytes(f.size) }} · 上传于 {{ formatDate(f.createdAt) }}
                      <el-tag v-if="f.isPrimary === 1" size="small" type="success" effect="light" style="margin-left: 8px">主文件</el-tag>
                    </div>
                  </div>
                </div>
                <el-button type="primary" :loading="downloadingId === f.id" @click="download(f)">
                  <el-icon class="el-icon--left"><Download /></el-icon> 下载
                </el-button>
              </div>
              <div class="hash-grid">
                <div class="hash-item" @click="copyHash(f.sha256, 'SHA-256')">
                  <span class="hash-label">SHA-256</span>
                  <span class="mono hash-value">{{ f.sha256 }}</span>
                  <el-icon class="copy-ico"><CopyDocument /></el-icon>
                </div>
                <div class="hash-item" @click="copyHash(f.sha1, 'SHA-1')">
                  <span class="hash-label">SHA-1</span>
                  <span class="mono hash-value">{{ f.sha1 }}</span>
                  <el-icon class="copy-ico"><CopyDocument /></el-icon>
                </div>
                <div class="hash-item" @click="copyHash(f.md5, 'MD5')">
                  <span class="hash-label">MD5</span>
                  <span class="mono hash-value">{{ f.md5 }}</span>
                  <el-icon class="copy-ico"><CopyDocument /></el-icon>
                </div>
              </div>
            </div>
          </div>

          <div class="vp-card block">
            <h3 class="block-title"><el-icon><Share /></el-icon> 依赖清单 <span class="count-pill">{{ detail.dependencies.length }}</span></h3>
            <div v-if="detail.dependencies.length === 0" class="empty-box">该版本未声明额外依赖</div>
            <el-table v-else :data="detail.dependencies" size="default">
              <el-table-column label="依赖包" min-width="240">
                <template #default="{ row }">
                  <router-link :to="`/dependencies/${row.targetPackageId}`" class="dep-link">
                    <span class="dep-coord">{{ row.namespace }}:{{ row.packageName }}</span>
                    <span class="dep-display">{{ row.displayName }}</span>
                  </router-link>
                </template>
              </el-table-column>
              <el-table-column label="版本约束" min-width="180">
                <template #default="{ row }">
                  <span v-if="row.targetVersion" class="mono">=<span class="strong">{{ row.targetVersion }}</span></span>
                  <span v-else class="mono range-chip">{{ row.versionRange }}</span>
                </template>
              </el-table-column>
              <el-table-column label="类型" width="100" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.required ? 'danger' : 'info'" effect="light" size="small" round>{{ row.required ? '必选' : '可选' }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>

        <div class="side-col">
          <div class="vp-card side-card">
            <div class="side-soft">
              <div class="side-icon">{{ detail.software.name.slice(0, 1) }}</div>
              <div>
                <b>{{ detail.software.name }}</b>
                <div class="mono muted" style="font-size: 11.5px">{{ detail.software.code }}</div>
              </div>
            </div>
            <p class="side-desc">{{ detail.software.summary }}</p>
            <el-button type="primary" round style="width: 100%" @click="router.push(`/softwares/${detail.software.id}`)">查看软件其他版本</el-button>
            <el-button round style="width: 100%; margin: 10px 0 0" @click="router.push('/instances/new')">用这个版本创建实例</el-button>
          </div>
          <div class="vp-card tip-card">
            <h4><el-icon><Lock /></el-icon> 安全下载说明</h4>
            <ul>
              <li>下载链接为短时效签名票据，过期后重新点击下载即可。</li>
              <li>下载完成后建议核对 SHA-256 校验值。</li>
              <li>平台只分发文件，不会在你的电脑上安装或运行任何程序。</li>
            </ul>
          </div>
        </div>
      </div>
    </template>
    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="版本不存在或尚未发布">
        <el-button type="primary" @click="router.push('/softwares')">返回软件列表</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.crumb { margin-bottom: 16px; }
.head-card {
  padding: 26px 30px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
  margin-bottom: 18px;
  background:
    radial-gradient(520px 220px at 96% 0%, rgba(31, 111, 235, 0.1), transparent 70%),
    #fff;
}
.ver-badges {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}
.head-left h1 {
  margin: 0 0 10px;
  font-size: 26px;
  letter-spacing: 0.4px;
}
.head-left h1 span {
  color: var(--vp-primary);
  margin-left: 8px;
}
.meta-line {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  color: var(--vp-muted);
  font-size: 13px;
}
.meta-line span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 292px;
  gap: 18px;
  align-items: start;
}
.main-col {
  display: grid;
  gap: 18px;
  min-width: 0;
}
.block {
  padding: 22px 24px;
}
.block-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 16px;
  font-size: 16px;
}
.block-title .el-icon {
  color: var(--vp-primary);
}
.count-pill {
  background: #eef4ff;
  color: var(--vp-primary);
  border-radius: 999px;
  font-size: 12px;
  padding: 1px 9px;
  font-weight: 600;
}
.file-card {
  border: 1px solid var(--vp-border);
  border-radius: 12px;
  padding: 16px;
  margin-bottom: 12px;
  background: #fbfdff;
}
.file-card:last-child {
  margin-bottom: 0;
}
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
  background: linear-gradient(135deg, #1f6feb, #3b8cff);
  color: #fff;
  font-weight: 800;
  font-size: 11px;
  letter-spacing: 0.5px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.file-name b {
  font-size: 14.5px;
  word-break: break-all;
}
.file-sub {
  color: var(--vp-muted);
  font-size: 12px;
  margin-top: 4px;
}
.hash-grid {
  display: grid;
  gap: 6px;
}
.hash-item {
  display: flex;
  align-items: center;
  gap: 10px;
  background: #fff;
  border: 1px solid #e8eef6;
  border-radius: 8px;
  padding: 7px 10px;
  cursor: pointer;
  transition: border-color 0.15s ease;
}
.hash-item:hover {
  border-color: #b8d1ff;
}
.hash-label {
  width: 64px;
  flex-shrink: 0;
  font-size: 11.5px;
  font-weight: 700;
  color: #5c7290;
}
.hash-value {
  flex: 1;
  min-width: 0;
  font-size: 11.8px;
  color: #2a3f5c;
}
.copy-ico {
  color: #9fb0c6;
  flex-shrink: 0;
}
.dep-link {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.dep-coord {
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 13px;
  color: var(--vp-primary);
  font-weight: 600;
}
.dep-display {
  font-size: 12px;
  color: var(--vp-muted);
}
.range-chip {
  background: #eef4ff;
  color: #2654a8;
  border-radius: 6px;
  padding: 3px 8px;
}
.strong {
  font-weight: 700;
  color: #0d1b2f;
}
.side-col {
  display: grid;
  gap: 16px;
  position: sticky;
  top: 90px;
}
.side-card {
  padding: 20px;
}
.side-soft {
  display: flex;
  align-items: center;
  gap: 11px;
  margin-bottom: 12px;
}
.side-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  color: #fff;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
}
.side-desc {
  margin: 0 0 16px;
  color: #5b6d86;
  font-size: 13px;
  line-height: 1.7;
}
.tip-card {
  padding: 18px 20px;
  background: #f8fbff;
}
.tip-card h4 {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 8px;
  font-size: 13.5px;
  color: #28456c;
}
.tip-card ul {
  margin: 0;
  padding-left: 18px;
  color: #60738d;
  font-size: 12.5px;
  line-height: 1.85;
}
@media (max-width: 960px) {
  .detail-grid {
    grid-template-columns: 1fr;
  }
  .side-col {
    position: static;
  }
}
</style>

