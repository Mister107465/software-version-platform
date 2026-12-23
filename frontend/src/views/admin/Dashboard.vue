<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { ROLE_LABELS, type DashboardStats } from '@/types'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const stats = ref<DashboardStats | null>(null)
const chartEl = ref<HTMLDivElement | null>(null)
let chart: any = null
let resizeHandler: (() => void) | null = null

const roleLabels = computed(() => (auth.user?.roles || []).map((r) => ROLE_LABELS[r] || r).join('、'))

const cards = computed(() => {
  const s = stats.value
  if (!s) return []
  return [
    { label: '软件条目', value: s.softwareCount, unit: '个', icon: 'Box', color: '#1f6feb', foot: '平台上架与归档的软件' },
    { label: '已发布版本', value: s.releasedVersionCount, unit: '个', icon: 'Files', color: '#0e9f8e', foot: '当前可公开展示与下载的版本' },
    { label: '依赖包', value: s.depPackageCount, unit: '个', icon: 'Grid', color: '#7c5cfc', foot: `其中已发布依赖版本 ${s.releasedDepVersionCount} 个` },
    { label: '注册用户', value: s.userCount, unit: '人', icon: 'User', color: '#e07b1a', foot: '未删除账号总数' },
    { label: '云端实例', value: s.instanceCount, unit: '个', icon: 'Monitor', color: '#d6456b', foot: '用户创建且未删除的实例' },
    { label: '文件下载', value: s.downloadCount, unit: '次', icon: 'Download', color: '#2b8cbe', foot: '已成功签发的下载记录' },
    { label: '日志文件', value: s.logCount, unit: '份', icon: 'Document', color: '#5c7cfa', foot: '预检日志与用户上传日志' }
  ]
})

const topMax = computed(() => Math.max(1, ...(stats.value?.topDownloads || []).map((d) => d.count)))

async function loadStats() {
  loading.value = true
  try {
    stats.value = await api.get<DashboardStats>('/admin/dashboard/stats')
    await nextTick()
    renderChart()
  } catch {
    stats.value = null
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartEl.value || !stats.value) return
  if (!chart) chart = echarts.init(chartEl.value)
  const trend = stats.value.downloadsTrend || []
  chart.setOption({
    grid: { left: 46, right: 22, top: 28, bottom: 30 },
    tooltip: { trigger: 'axis', valueFormatter: (value: number) => `${value} 次` },
    xAxis: {
      type: 'category', boundaryGap: false, data: trend.map((p) => p.date.slice(5)),
      axisLine: { lineStyle: { color: '#d7e1ee' } }, axisTick: { show: false }, axisLabel: { color: '#7689a3' }
    },
    yAxis: {
      type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#7689a3' }
    },
    series: [{
      name: '下载次数', type: 'line', smooth: true, symbol: 'circle', symbolSize: 8,
      data: trend.map((p) => p.count),
      lineStyle: { width: 3, color: '#1f6feb' }, itemStyle: { color: '#1f6feb', borderColor: '#fff', borderWidth: 2 },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(31,111,235,0.26)' }, { offset: 1, color: 'rgba(31,111,235,0.02)' }
        ])
      }
    }]
  })
}

const quickLinks = [
  { title: '软件与版本', desc: '创建软件条目与版本草稿，上传制品并提交审核', path: '/admin/softwares', perms: ['version:write', 'version:review', 'version:publish'], icon: 'Box' },
  { title: '审核工作台', desc: '审核待发布的版本，通过、驳回或发布', path: '/admin/reviews', perms: ['version:review', 'version:publish'], icon: 'Stamp' },
  { title: '依赖管理', desc: '维护依赖包、版本、文件与传递依赖关系', path: '/admin/dependencies', perms: ['dep:write', 'dep:publish'], icon: 'Files' },
  { title: '不兼容规则', desc: '配置依赖包之间的冲突范围与提示级别', path: '/admin/conflicts', perms: ['dep:write'], icon: 'WarningFilled' },
  { title: '分发源', desc: '维护下载源优先级、启停与健康检查', path: '/admin/sources', perms: ['source:manage'], icon: 'Connection' },
  { title: '用户管理', desc: '查询用户、启停账号、分配角色', path: '/admin/users', perms: ['user:manage'], icon: 'User' },
  { title: '角色权限', desc: '维护角色与权限点，控制后台功能访问', path: '/admin/roles', perms: ['role:manage'], icon: 'Key' },
  { title: '审计日志', desc: '查看登录、发布、权限变更等关键操作记录', path: '/admin/audit', perms: ['audit:read'], icon: 'Document' }
]
const visibleLinks = computed(() => quickLinks.filter((l) => auth.hasAny(l.perms)))

onMounted(() => {
  loadStats()
  resizeHandler = () => chart?.resize()
  window.addEventListener('resize', resizeHandler)
})

onBeforeUnmount(() => {
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div>
    <div class="hello vp-card">
      <div>
        <div class="hello-title">你好，{{ auth.user?.nickname || auth.user?.username }}</div>
        <p>当前身份：{{ roleLabels }}。下方统计数据实时来自平台数据库。</p>
      </div>
      <div class="hello-actions">
        <el-button round plain @click="loadStats"><el-icon><Refresh /></el-icon> 刷新数据</el-button>
        <div class="hello-icon"><el-icon :size="38"><DataBoard /></el-icon></div>
      </div>
    </div>

    <div v-loading="loading" class="dashboard-body">
      <div class="stat-grid">
        <div v-for="c in cards" :key="c.label" class="vp-card stat-card">
          <div class="stat-icon" :style="{ background: c.color + '16', color: c.color }">
            <el-icon :size="22"><component :is="c.icon" /></el-icon>
          </div>
          <div class="stat-main">
            <div class="stat-label">{{ c.label }}</div>
            <div class="stat-value">{{ c.value }} <small>{{ c.unit }}</small></div>
          </div>
          <div class="stat-foot">{{ c.foot }}</div>
        </div>
      </div>

      <div class="charts-row">
        <div class="vp-card chart-card">
          <div class="card-head">
            <div>
              <h3>近 7 天下载趋势</h3>
              <p>按文件票据实际下载记录统计（含版本主文件与依赖文件）</p>
            </div>
            <el-tag type="primary" effect="light" round>总计 {{ stats?.downloadCount ?? 0 }} 次</el-tag>
          </div>
          <div ref="chartEl" class="chart"></div>
        </div>
        <div class="vp-card top-card">
          <div class="card-head">
            <div>
              <h3>热门下载文件</h3>
              <p>累计下载次数 Top 6</p>
            </div>
          </div>
          <div v-if="stats && stats.topDownloads.length" class="top-list">
            <div v-for="(d, idx) in stats.topDownloads" :key="d.fileType + d.fileId" class="top-item">
              <div class="rank" :class="{ gold: idx === 0, silver: idx === 1, bronze: idx === 2 }">{{ idx + 1 }}</div>
              <div class="top-info">
                <div class="top-name" :title="d.fileName">{{ d.fileName }}</div>
                <div class="top-meta">
                  <el-tag size="small" effect="plain" round>{{ d.fileType === 'VERSION_FILE' ? '版本制品' : '依赖文件' }}</el-tag>
                  <div class="bar"><div class="bar-in" :style="{ width: (d.count / topMax * 100) + '%' }"></div></div>
                </div>
              </div>
              <div class="top-count"><b>{{ d.count }}</b><small>次</small></div>
            </div>
          </div>
          <div v-else class="top-empty">
            <el-icon :size="30"><Download /></el-icon>
            <p>还没有下载记录。<br />在版本详情或依赖详情下载文件后，这里会显示热门排行。</p>
          </div>
        </div>
      </div>

      <div class="vp-card links-card">
        <div class="card-head" style="margin-bottom: 14px">
          <div>
            <h3>快捷入口</h3>
            <p>只展示当前角色有权限访问的后台功能</p>
          </div>
        </div>
        <div class="quick-grid">
          <div v-for="l in visibleLinks" :key="l.path" class="quick-card" @click="router.push(l.path)">
            <div class="quick-icon"><el-icon :size="21"><component :is="l.icon" /></el-icon></div>
            <div class="quick-info">
              <h4>{{ l.title }}</h4>
              <p>{{ l.desc }}</p>
            </div>
            <el-icon class="quick-arrow"><ArrowRight /></el-icon>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.hello {
  padding: 24px 28px; display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap;
  background: radial-gradient(420px 180px at 95% 10%, rgba(19, 184, 166, 0.16), transparent 70%), #fff; margin-bottom: 18px;
}
.hello-title { font-size: 21px; font-weight: 700; margin-bottom: 6px; }
.hello p { margin: 0; color: var(--vp-muted); font-size: 13.2px; }
.hello-actions { display: flex; align-items: center; gap: 14px; }
.hello-icon { width: 62px; height: 62px; border-radius: 17px; display: flex; align-items: center; justify-content: center; color: #1f6feb; background: #eaf2ff; }
.dashboard-body { min-height: 200px; }
.stat-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(215px, 1fr)); gap: 14px; margin-bottom: 16px; }
.stat-card { padding: 16px 18px 14px; display: grid; grid-template-columns: 44px 1fr; gap: 4px 12px; align-items: center; }
.stat-icon { width: 44px; height: 44px; border-radius: 12px; display: flex; align-items: center; justify-content: center; grid-row: span 2; }
.stat-label { font-size: 12.5px; color: var(--vp-muted); }
.stat-value { font-size: 23px; font-weight: 800; color: #0f2744; line-height: 1.2; }
.stat-value small { font-size: 12px; font-weight: 500; color: var(--vp-muted); }
.stat-foot { grid-column: 1 / -1; font-size: 11.8px; color: #8798ae; margin-top: 7px; padding-top: 8px; border-top: 1px dashed #eef2f7; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.charts-row { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(0, 1fr); gap: 16px; margin-bottom: 16px; }
.chart-card, .top-card { padding: 20px 22px; }
.card-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; margin-bottom: 8px; }
.card-head h3 { margin: 0 0 4px; font-size: 16px; }
.card-head p { margin: 0; color: var(--vp-muted); font-size: 12.3px; }
.chart { height: 262px; width: 100%; }
.top-list { display: grid; gap: 5px; margin-top: 8px; }
.top-item { display: flex; align-items: center; gap: 11px; padding: 7px 0; }
.rank { width: 25px; height: 25px; border-radius: 8px; flex-shrink: 0; display: flex; align-items: center; justify-content: center; font-weight: 800; font-size: 12px; background: #eef3fa; color: #657a96; }
.rank.gold { background: #fff3d6; color: #b77906; }
.rank.silver { background: #eef1f6; color: #64748b; }
.rank.bronze { background: #ffeadd; color: #ad5a1b; }
.top-info { flex: 1; min-width: 0; }
.top-name { font-size: 12.8px; font-weight: 600; color: #1e3350; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.top-meta { display: flex; align-items: center; gap: 7px; margin-top: 4px; }
.bar { flex: 1; height: 5px; border-radius: 3px; background: #eef3fa; overflow: hidden; }
.bar-in { height: 100%; border-radius: 3px; background: linear-gradient(90deg, #1f6feb, #13b8a6); }
.top-count { flex-shrink: 0; color: #1b385c; font-size: 14px; }
.top-count small { font-size: 11px; color: var(--vp-muted); margin-left: 2px; }
.top-empty { text-align: center; color: #8a9ab0; padding: 34px 12px; font-size: 12.8px; line-height: 1.8; }
.top-empty .el-icon { color: #b7c6da; margin-bottom: 6px; }
.links-card { padding: 20px 22px; }
.quick-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(250px, 1fr)); gap: 12px; }
.quick-card { display: flex; align-items: center; gap: 12px; padding: 14px; border: 1px solid var(--vp-border); border-radius: 12px; cursor: pointer; transition: all 0.17s ease; background: #fcfdff; }
.quick-card:hover { border-color: #c0d6ff; background: #f7faff; transform: translateY(-2px); }
.quick-icon { width: 40px; height: 40px; flex-shrink: 0; border-radius: 11px; display: flex; align-items: center; justify-content: center; color: #0e9f8e; background: #e4f8f5; }
.quick-info { flex: 1; min-width: 0; }
.quick-info h4 { margin: 0 0 3px; font-size: 14px; }
.quick-info p { margin: 0; color: var(--vp-muted); font-size: 12px; line-height: 1.55; }
.quick-arrow { color: #b4c2d6; flex-shrink: 0; }
@media (max-width: 980px) { .charts-row { grid-template-columns: 1fr; } }
</style>
