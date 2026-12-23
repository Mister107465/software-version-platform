<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '@/api/http'
import { SOFTWARE_CATEGORY_LABELS, type SoftwareVO } from '@/types'

const router = useRouter()
const loading = ref(false)
const list = ref<SoftwareVO[]>([])
const query = reactive({ keyword: '', category: '' })
const categoryOptions = Object.entries(SOFTWARE_CATEGORY_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  loading.value = true
  try {
    list.value = await api.get<SoftwareVO[]>('/softwares', {
      params: { keyword: query.keyword || undefined, category: query.category || undefined }
    })
  } finally {
    loading.value = false
  }
}

function reset() {
  query.keyword = ''
  query.category = ''
  load()
}

function categoryLabel(category: string) {
  return SOFTWARE_CATEGORY_LABELS[category] || category
}

const palette = ['#1f6feb', '#0e9f8e', '#7c5cfc', '#e07b1a', '#d6456b', '#2b8cbe']
function tone(id: number) {
  return palette[Math.abs(Number(id) || 0) % palette.length]
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-head">
      <div>
        <h1 class="page-title">软件版本</h1>
        <p class="page-subtitle">浏览平台上架的软件，查看已发布的版本、更新日志与依赖清单。</p>
      </div>
    </div>
    <div class="vp-card filter-bar">
      <el-input v-model="query.keyword" placeholder="搜索软件名称、编码或简介" clearable style="max-width: 330px" size="large"
                @keyup.enter="load">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-select v-model="query.category" placeholder="全部分类" clearable size="large" style="width: 170px">
        <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-button type="primary" size="large" @click="load">查询</el-button>
      <el-button size="large" @click="reset">重置</el-button>
    </div>

    <div v-loading="loading" class="software-grid">
      <div v-for="s in list" :key="s.id" class="vp-card software-card" @click="router.push(`/softwares/${s.id}`)">
        <div class="card-top">
          <div class="soft-icon" :style="{ background: tone(s.id) }">{{ s.name.slice(0, 1) }}</div>
          <div class="soft-title">
            <h3>{{ s.name }}</h3>
            <div class="soft-code">{{ s.code }}</div>
          </div>
          <el-tag size="small" effect="plain" round>{{ categoryLabel(s.category) }}</el-tag>
        </div>
        <p class="soft-summary">{{ s.summary || '暂无简介' }}</p>
        <div class="card-bottom">
          <div class="version-info">
            <template v-if="s.latestVersion">
              <span class="latest-label">最新稳定版</span>
              <span class="latest-ver">v{{ s.latestVersion }}</span>
            </template>
            <span v-else class="muted">暂未发布稳定版</span>
          </div>
          <el-button type="primary" text>查看版本 <el-icon><Right /></el-icon></el-button>
        </div>
        <div class="version-count">共 {{ s.versionCount }} 个可下载版本</div>
      </div>
    </div>
    <div v-if="!loading && list.length === 0" class="vp-card empty-box">
      <el-empty description="没有找到匹配的软件，换个关键词试试" />
    </div>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 16px;
}
.filter-bar {
  padding: 16px 18px;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 20px;
}
.software-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 18px;
  min-height: 160px;
}
.software-card {
  padding: 22px 22px 16px;
  cursor: pointer;
  transition: all 0.2s ease;
  display: flex;
  flex-direction: column;
}
.software-card:hover {
  transform: translateY(-4px);
  border-color: #c7dbff;
  box-shadow: 0 18px 40px rgba(16, 33, 58, 0.1);
}
.card-top {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}
.soft-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  color: #fff;
  font-size: 21px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 8px 18px rgba(16, 33, 58, 0.16);
}
.soft-title {
  flex: 1;
  min-width: 0;
}
.soft-title h3 {
  margin: 0 0 3px;
  font-size: 17px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.soft-code {
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 12px;
  color: var(--vp-muted);
}
.soft-summary {
  color: #556882;
  font-size: 13.8px;
  line-height: 1.75;
  margin: 0 0 18px;
  min-height: 48px;
  flex: 1;
}
.card-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-top: 14px;
  border-top: 1px dashed var(--vp-border);
}
.version-info {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.latest-label {
  font-size: 12px;
  color: var(--vp-muted);
}
.latest-ver {
  font-weight: 700;
  color: #0e8a7a;
  font-size: 15px;
}
.version-count {
  color: #8a9ab0;
  font-size: 12px;
  margin-top: 8px;
}
@media (max-width: 640px) {
  .software-grid {
    grid-template-columns: 1fr;
  }
}
</style>

