<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import { CHANNEL_LABELS, type InstanceVO } from '@/types'
import { formatDate, shortHash } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const list = ref<InstanceVO[]>([])
const actingId = ref<number | null>(null)

async function load() {
  loading.value = true
  try {
    list.value = await api.get<InstanceVO[]>('/instances')
  } finally {
    loading.value = false
  }
}

function lockMeta(status: string) {
  if (status === 'VALID') return { type: 'success' as const, text: '依赖已锁定' }
  if (status === 'OUTDATED') return { type: 'danger' as const, text: '锁定已过期' }
  return { type: 'info' as const, text: '尚未解析' }
}

async function copyInstance(row: InstanceVO) {
  actingId.value = row.id
  try {
    const created = await api.post<InstanceVO>(`/instances/${row.id}/copy`)
    ElMessage.success(`已复制为「${created.name}」`)
    await load()
  } finally {
    actingId.value = null
  }
}

async function removeInstance(row: InstanceVO) {
  try {
    await ElMessageBox.confirm(`确定删除实例「${row.name}」吗？删除后实例配置与锁定清单将不再可见。`, '删除实例', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/instances/${row.id}`)
  ElMessage.success('实例已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="head-row">
      <div>
        <h1 class="page-title">我的实例</h1>
        <p class="page-subtitle">实例是保存在云端的配置记录：绑定软件版本、锁定依赖、保存配置并生成启动方案。平台不会写入你的电脑或执行任何程序。</p>
      </div>
      <el-button type="primary" size="large" round @click="router.push('/instances/new')">
        <el-icon class="el-icon--left"><Plus /></el-icon> 创建实例
      </el-button>
    </div>

    <div v-loading="loading" class="instance-grid">
      <div v-for="row in list" :key="row.id" class="vp-card inst-card">
        <div class="card-head">
          <div class="inst-icon">{{ row.name.slice(0, 1) }}</div>
          <div class="inst-title">
            <h3>{{ row.name }}</h3>
            <div class="inst-sub">{{ row.softwareName || '软件' }} <span class="ver">v{{ row.versionNo }}</span>
              <el-tag size="small" effect="plain" round style="margin-left: 4px">{{ CHANNEL_LABELS[row.versionChannel || ''] || row.versionChannel }}</el-tag>
            </div>
          </div>
          <el-tag :type="lockMeta(row.lockStatus).type" effect="light" round>{{ lockMeta(row.lockStatus).text }}</el-tag>
        </div>
        <p class="inst-desc">{{ row.description || '暂无备注' }}</p>
        <div class="inst-stats">
          <div class="stat"><span>已锁定依赖</span><b>{{ row.resolution?.resolved?.length ?? 0 }} 个</b></div>
          <div class="stat"><span>可见性</span><b>{{ row.visibility === 'PUBLIC' ? '公开只读' : '仅自己可见' }}</b></div>
          <div class="stat"><span>最近更新</span><b>{{ formatDate(row.updatedAt) }}</b></div>
        </div>
        <div class="inst-hash">
          <span class="muted">锁定清单哈希</span>
          <span class="mono">{{ row.lockHash ? shortHash(row.lockHash, 24) : '-' }}</span>
        </div>
        <div class="card-actions">
          <el-button type="primary" round style="flex: 1" @click="router.push(`/instances/${row.id}`)">进入工作台</el-button>
          <el-button round :loading="actingId === row.id" @click="copyInstance(row)">复制</el-button>
          <el-button round plain type="danger" @click="removeInstance(row)">删除</el-button>
        </div>
      </div>
    </div>

    <div v-if="!loading && list.length === 0" class="vp-card empty-box">
      <el-empty description="还没有实例，从选择一个已发布版本开始吧">
        <el-button type="primary" round @click="router.push('/instances/new')">创建第一个实例</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.head-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  flex-wrap: wrap;
}
.instance-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(380px, 1fr));
  gap: 18px;
  min-height: 140px;
}
.inst-card {
  padding: 22px 22px 18px;
  display: flex;
  flex-direction: column;
}
.card-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.inst-icon {
  width: 46px;
  height: 46px;
  border-radius: 13px;
  flex-shrink: 0;
  background: linear-gradient(135deg, #0d1b2f, #1f6feb);
  color: #fff;
  font-weight: 800;
  font-size: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.inst-title { flex: 1; min-width: 0; }
.inst-title h3 { margin: 0 0 4px; font-size: 17px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.inst-sub { font-size: 12.8px; color: var(--vp-muted); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.inst-sub .ver { color: var(--vp-primary); font-weight: 700; }
.inst-desc {
  color: #566a84; font-size: 13.2px; line-height: 1.7; margin: 0 0 14px; min-height: 22px;
}
.inst-stats {
  display: grid;
  grid-template-columns: 1fr 1fr 1.3fr;
  gap: 8px;
  background: #f8fafd;
  border-radius: 10px;
  padding: 11px 12px;
  margin-bottom: 12px;
}
.stat { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.stat span { font-size: 11.5px; color: #8395ab; }
.stat b { font-size: 12.8px; color: #24344d; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.inst-hash {
  display: flex; justify-content: space-between; gap: 8px; font-size: 11.8px; margin-bottom: 16px;
  padding: 0 2px;
}
.inst-hash .mono { color: #4b6283; }
.card-actions { display: flex; gap: 8px; margin-top: auto; }
.card-actions .el-button + .el-button { margin-left: 0; }
@media (max-width: 640px) {
  .instance-grid { grid-template-columns: 1fr; }
  .inst-stats { grid-template-columns: 1fr 1fr; }
}
</style>

