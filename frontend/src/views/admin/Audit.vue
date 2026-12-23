<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { api } from '@/api/http'
import type { OperationLog, PageResult } from '@/types'
import { formatDate } from '@/utils/format'

const loading = ref(false)
const logs = ref<OperationLog[]>([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, module: '', result: '', keyword: '' })
const detail = reactive({ visible: false, log: null as OperationLog | null })

const modules = [
  { label: '认证', value: 'auth' },
  { label: '用户', value: 'user' },
  { label: '角色', value: 'role' },
  { label: '软件', value: 'software' },
  { label: '版本', value: 'version' },
  { label: '依赖', value: 'dependency' },
  { label: '分发源', value: 'source' },
  { label: '实例', value: 'instance' },
  { label: '启动', value: 'launch' },
  { label: '日志', value: 'log' }
]

async function load() {
  loading.value = true
  try {
    const data = await api.get<PageResult<OperationLog>>('/admin/audit-logs', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        module: query.module || undefined,
        result: query.result || undefined,
        keyword: query.keyword || undefined
      }
    })
    logs.value = data.records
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
  query.module = ''
  query.result = ''
  query.keyword = ''
  query.pageNum = 1
  load()
}

function pretty(text?: string) {
  if (!text) return '-'
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch {
    return text
  }
}

onMounted(load)
</script>

<template>
  <div class="vp-card panel">
    <div class="toolbar">
      <el-select v-model="query.module" placeholder="业务模块" clearable style="width: 130px">
        <el-option v-for="m in modules" :key="m.value" :label="m.label" :value="m.value" />
      </el-select>
      <el-select v-model="query.result" placeholder="结果" clearable style="width: 120px">
        <el-option label="成功" value="SUCCESS" />
        <el-option label="失败" value="FAILURE" />
      </el-select>
      <el-input v-model="query.keyword" placeholder="操作人 / 动作 / 对象 / 详情" clearable style="width: 250px" @keyup.enter="search" />
      <el-button type="primary" @click="search"><el-icon><Search /></el-icon> 查询</el-button>
      <el-button @click="reset">重置</el-button>
      <div class="spacer"></div>
      <span class="muted" style="font-size: 13px">共 {{ total }} 条</span>
    </div>
    <el-table v-loading="loading" :data="logs" stripe>
      <el-table-column label="时间" width="168">
        <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作人" width="120">
        <template #default="{ row }">{{ row.operatorName || '-' }}</template>
      </el-table-column>
      <el-table-column label="模块" width="100">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.module }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作" min-width="140" />
      <el-table-column label="对象" min-width="150">
        <template #default="{ row }">
          <span v-if="row.targetType">{{ row.targetType }} #{{ row.targetId || '-' }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" width="86">
        <template #default="{ row }">
          <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">{{ row.result === 'SUCCESS' ? '成功' : '失败' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="IP" width="130">
        <template #default="{ row }">{{ row.ip || '-' }}</template>
      </el-table-column>
      <el-table-column label="详情" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="detail.log = row; detail.visible = true">查看</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="pager">
      <el-pagination background layout="total, sizes, prev, pager, next" :total="total"
                     v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
                     :page-sizes="[10, 20, 50]" @current-change="load" @size-change="search" />
    </div>

    <el-dialog v-model="detail.visible" title="审计日志详情" width="620px">
      <template v-if="detail.log">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="时间">{{ formatDate(detail.log.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="操作人">{{ detail.log.operatorName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="模块">{{ detail.log.module }}</el-descriptions-item>
          <el-descriptions-item label="动作">{{ detail.log.action }}</el-descriptions-item>
          <el-descriptions-item label="对象">{{ detail.log.targetType || '-' }} #{{ detail.log.targetId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结果">{{ detail.log.result }}</el-descriptions-item>
          <el-descriptions-item label="IP" :span="2">{{ detail.log.ip || '-' }}</el-descriptions-item>
          <el-descriptions-item label="User-Agent" :span="2">{{ detail.log.userAgent || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="detail-title">详情</div>
        <pre class="code-block">{{ pretty(detail.log.detailJson) }}</pre>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.panel {
  padding: 20px 22px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
.detail-title {
  font-weight: 600;
  margin: 18px 0 8px;
  font-size: 13.5px;
}
</style>
