<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '@/api/http'
import { DEP_CATEGORY_LABELS, type DepPackage, type PageResult } from '@/types'

const router = useRouter()
const loading = ref(false)
const list = ref<DepPackage[]>([])
const total = ref(0)
const query = reactive({ keyword: '', category: '', pageNum: 1, pageSize: 12 })
const categoryOptions = Object.entries(DEP_CATEGORY_LABELS).map(([value, label]) => ({ value, label }))

const categoryTone: Record<string, string> = { LIB: '#1f6feb', PLUGIN: '#7c5cfc', RUNTIME: '#0e9f8e', ASSET: '#e07b1a' }

async function load() {
  loading.value = true
  try {
    const data = await api.get<PageResult<DepPackage>>('/dep-packages', {
      params: {
        keyword: query.keyword || undefined,
        category: query.category || undefined,
        pageNum: query.pageNum,
        pageSize: query.pageSize
      }
    })
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  load()
}

function reset() {
  query.keyword = ''
  query.category = ''
  query.pageNum = 1
  load()
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <h1 class="page-title">依赖库</h1>
    <p class="page-subtitle">按坐标检索可复用的依赖包，查看每个版本的制品文件、校验和与传递依赖。</p>
    <div class="vp-card filter-bar">
      <el-input v-model="query.keyword" placeholder="搜索坐标、名称或描述" clearable style="max-width: 340px" size="large"
                @keyup.enter="search">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-select v-model="query.category" placeholder="全部分类" clearable size="large" style="width: 160px">
        <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-button type="primary" size="large" @click="search">查询</el-button>
      <el-button size="large" @click="reset">重置</el-button>
      <div class="spacer" style="flex: 1"></div>
      <span class="muted" style="font-size: 13px">共 {{ total }} 个依赖包</span>
    </div>

    <div v-loading="loading" class="dep-grid">
      <div v-for="p in list" :key="p.id" class="vp-card dep-card" @click="router.push(`/dependencies/${p.id}`)">
        <div class="dep-head">
          <div class="pkg-icon" :style="{ background: (categoryTone[p.category] || '#1f6feb') + '18', color: categoryTone[p.category] || '#1f6feb' }">
            <el-icon :size="22"><Box /></el-icon>
          </div>
          <div class="dep-title">
            <div class="coord">{{ p.namespace }}:{{ p.name }}</div>
            <div class="display-name">{{ p.displayName }}</div>
          </div>
          <el-tag size="small" effect="light" round>{{ DEP_CATEGORY_LABELS[p.category] || p.category }}</el-tag>
        </div>
        <p class="dep-desc">{{ p.description || '暂无描述' }}</p>
        <div class="dep-foot">
          <span v-if="p.license"><el-icon><Medal /></el-icon> {{ p.license }}</span>
          <span v-else class="muted">未声明许可证</span>
          <span class="view-link">查看版本 <el-icon><Right /></el-icon></span>
        </div>
      </div>
    </div>
    <div v-if="!loading && list.length === 0" class="vp-card empty-box">
      <el-empty description="没有找到匹配的依赖包" />
    </div>
    <div v-if="total > query.pageSize" class="pager-wrap">
      <el-pagination background layout="prev, pager, next" :total="total" v-model:current-page="query.pageNum"
                     v-model:page-size="query.pageSize" @current-change="load" />
    </div>
  </div>
</template>

<style scoped>
.filter-bar {
  padding: 16px 18px;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 20px;
}
.dep-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(330px, 1fr));
  gap: 16px;
  min-height: 140px;
}
.dep-card {
  padding: 20px 20px 14px;
  cursor: pointer;
  transition: all 0.2s ease;
  display: flex;
  flex-direction: column;
}
.dep-card:hover {
  transform: translateY(-3px);
  border-color: #c7dbff;
  box-shadow: 0 16px 36px rgba(16, 33, 58, 0.1);
}
.dep-head {
  display: flex;
  align-items: center;
  gap: 11px;
  margin-bottom: 12px;
}
.pkg-icon {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.dep-title {
  flex: 1;
  min-width: 0;
}
.coord {
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 13.5px;
  font-weight: 700;
  color: #0f2744;
  word-break: break-all;
}
.display-name {
  font-size: 12.5px;
  color: var(--vp-muted);
  margin-top: 3px;
}
.dep-desc {
  color: #556882;
  font-size: 13.2px;
  line-height: 1.75;
  margin: 0 0 16px;
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 46px;
}
.dep-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 12px;
  border-top: 1px dashed var(--vp-border);
  font-size: 12.2px;
  color: #6b7e96;
}
.dep-foot span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.view-link {
  color: var(--vp-primary);
  font-weight: 600;
}
.pager-wrap {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}
@media (max-width: 640px) {
  .dep-grid {
    grid-template-columns: 1fr;
  }
}
</style>

