<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '@/api/http'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  CHANNEL_LABELS, SOFTWARE_CATEGORY_LABELS, VERSION_STATUS_LABELS,
  type SoftwareVO, type SoftwareVersion
} from '@/types'
import { formatDate } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const software = ref<SoftwareVO | null>(null)
const versions = ref<SoftwareVersion[]>([])
const channel = ref('')

const channels = [
  { value: '', label: '全部通道' },
  { value: 'STABLE', label: '稳定版' },
  { value: 'BETA', label: '测试版' },
  { value: 'ALPHA', label: '预览版' }
]

async function loadSoftware() {
  loading.value = true
  try {
    software.value = await api.get<SoftwareVO>(`/softwares/${id.value}`)
  } finally {
    loading.value = false
  }
}

async function loadVersions() {
  versions.value = await api.get<SoftwareVersion[]>(`/softwares/${id.value}/versions`, {
    params: { channel: channel.value || undefined }
  })
}

async function loadAll() {
  try {
    await Promise.all([loadSoftware(), loadVersions()])
  } catch {
    // 拦截器已提示
  }
}

watch(id, loadAll, { immediate: true })
watch(channel, loadVersions)

function channelTag(channelValue: string) {
  return channelValue === 'STABLE' ? 'success' : channelValue === 'BETA' ? 'warning' : 'info'
}

function statusTag(status: string) {
  if (status === 'RELEASED') return 'success'
  if (status === 'DEPRECATED') return 'warning'
  return 'info'
}

function categoryLabel(category?: string) {
  return category ? (SOFTWARE_CATEGORY_LABELS[category] || category) : '-'
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/softwares' }">软件版本</el-breadcrumb-item>
      <el-breadcrumb-item>{{ software?.name || '软件详情' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <template v-if="software">
      <div class="vp-card head-card">
        <div class="soft-icon">{{ software.name.slice(0, 1) }}</div>
        <div class="head-main">
          <div class="title-line">
            <h1>{{ software.name }}</h1>
            <el-tag size="small" effect="plain" round>{{ categoryLabel(software.category) }}</el-tag>
            <el-tag v-if="software.latestVersion" size="small" type="success" effect="light" round>
              最新稳定版 v{{ software.latestVersion }}
            </el-tag>
          </div>
          <div class="code-line"><span class="mono">{{ software.code }}</span></div>
          <p class="summary">{{ software.summary || '暂无简介' }}</p>
        </div>
        <div class="head-stats">
          <div class="stat"><b>{{ software.versionCount }}</b><span>可下载版本</span></div>
          <div class="stat"><b>{{ versions[0]?.versionNo ? 'v' + versions[0].versionNo : '-' }}</b><span>最新发布</span></div>
        </div>
      </div>

      <div v-if="software.description" class="vp-card desc-card">
        <h3 class="card-title">软件介绍</h3>
        <MarkdownView :content="software.description" />
      </div>

      <div class="vp-card list-card">
        <div class="list-head">
          <div>
            <h3 class="card-title" style="margin-bottom: 4px">版本列表</h3>
            <span class="muted" style="font-size: 12.5px">仅展示已发布的正式/测试版本，点击查看更新日志、文件校验与依赖</span>
          </div>
          <el-radio-group v-model="channel" size="small">
            <el-radio-button v-for="c in channels" :key="c.value" :value="c.value">{{ c.label }}</el-radio-button>
          </el-radio-group>
        </div>
        <div v-if="versions.length === 0" class="empty-box">该通道下暂无可下载版本</div>
        <div v-for="v in versions" :key="v.id" class="version-row" @click="router.push(`/versions/${v.id}`)">
          <div class="ver-main">
            <div class="ver-line">
              <span class="ver-no">v{{ v.versionNo }}</span>
              <el-tag size="small" :type="channelTag(v.channel)" effect="light" round>{{ CHANNEL_LABELS[v.channel] || v.channel }}</el-tag>
              <el-tag size="small" :type="statusTag(v.status)" effect="plain" round>{{ VERSION_STATUS_LABELS[v.status] || v.status }}</el-tag>
              <el-tag v-if="v.channel === 'STABLE' && v.status === 'RELEASED' && software.latestVersion === v.versionNo" size="small" effect="dark" round>推荐</el-tag>
            </div>
            <div class="ver-meta">
              <span>发布日期：{{ v.releaseDate || formatDate(v.publishedAt).slice(0, 10) }}</span>
              <span v-if="v.publishedAt">上线时间：{{ formatDate(v.publishedAt) }}</span>
            </div>
          </div>
          <el-button type="primary" text>查看详情 <el-icon><Right /></el-icon></el-button>
        </div>
      </div>
    </template>
    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="软件不存在或已下架" />
    </div>
  </div>
</template>

<style scoped>
.crumb {
  margin-bottom: 16px;
}
.head-card {
  padding: 28px 30px;
  display: flex;
  align-items: center;
  gap: 22px;
  margin-bottom: 18px;
  background:
    radial-gradient(520px 220px at 96% 0%, rgba(19, 184, 166, 0.12), transparent 70%),
    #fff;
}
.soft-icon {
  width: 78px;
  height: 78px;
  border-radius: 20px;
  flex-shrink: 0;
  background: linear-gradient(135deg, #1f6feb, #13b8a6);
  color: #fff;
  font-size: 34px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 14px 28px rgba(31, 111, 235, 0.25);
}
.head-main {
  flex: 1;
  min-width: 0;
}
.title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.title-line h1 {
  margin: 0;
  font-size: 26px;
  letter-spacing: 0.5px;
}
.code-line {
  color: var(--vp-muted);
  margin: 4px 0 8px;
}
.summary {
  margin: 0;
  color: #566a84;
  font-size: 14px;
  line-height: 1.75;
}
.head-stats {
  display: flex;
  gap: 26px;
  flex-shrink: 0;
}
.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
}
.stat b {
  font-size: 19px;
  color: #0d1b2f;
}
.stat span {
  font-size: 12px;
  color: var(--vp-muted);
}
.desc-card {
  padding: 22px 28px;
  margin-bottom: 18px;
}
.card-title {
  font-size: 16px;
  margin: 0 0 12px;
}
.list-card {
  padding: 22px 26px 12px;
}
.list-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}
.version-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 16px 6px;
  border-top: 1px solid #eef2f7;
  cursor: pointer;
  transition: background 0.15s ease;
  border-radius: 10px;
}
.version-row:hover {
  background: #f8fbff;
}
.ver-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}
.ver-no {
  font-size: 17px;
  font-weight: 700;
  color: #0d1b2f;
  margin-right: 4px;
}
.ver-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  color: var(--vp-muted);
  font-size: 12.5px;
}
@media (max-width: 760px) {
  .head-card {
    flex-wrap: wrap;
    padding: 20px;
  }
  .head-stats {
    width: 100%;
    justify-content: flex-start;
  }
}
</style>

