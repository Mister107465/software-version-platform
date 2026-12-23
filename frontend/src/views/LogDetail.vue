<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import type { LogDetailVO, LogIssueVO } from '@/types'
import { formatBytes, formatDate } from '@/utils/format'
import { downloadLogFile } from '@/utils/download'

const route = useRoute()
const router = useRouter()
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const detail = ref<LogDetailVO | null>(null)
const downloading = ref(false)

async function load() {
  loading.value = true
  try {
    detail.value = await api.get<LogDetailVO>(`/logs/${id.value}`)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

watch(id, load, { immediate: true })

const errors = computed(() => detail.value?.issues.filter((i) => i.severity === 'ERROR') || [])
const warns = computed(() => detail.value?.issues.filter((i) => i.severity !== 'ERROR') || [])

function logTypeLabel(type?: string) {
  if (type === 'PRECHECK') return '平台预检日志'
  if (type === 'USER_UPLOAD') return '用户上传日志'
  return type || '-'
}

function parseStatusMeta(status?: string) {
  if (status === 'DONE') return { type: 'success' as const, text: '解析完成' }
  if (status === 'FAILED') return { type: 'danger' as const, text: '解析失败' }
  return { type: 'info' as const, text: '待解析' }
}

function severityMeta(issue: LogIssueVO) {
  if (issue.severity === 'ERROR') return { cls: 'error', label: '错误' }
  if (issue.severity === 'WARN') return { cls: 'warn', label: '警告' }
  return { cls: 'info', label: '提示' }
}

function backToInstance() {
  if (detail.value) {
    router.push({ path: `/instances/${detail.value.file.instanceId}`, query: { tab: 'logs' } })
  } else {
    router.push('/instances')
  }
}

async function download() {
  if (!detail.value) return
  downloading.value = true
  try {
    await downloadLogFile(detail.value.file.id, detail.value.file.fileName)
    ElMessage.success('已开始下载原始日志')
  } catch (e: any) {
    ElMessage.error(e.message || '下载失败')
  } finally {
    downloading.value = false
  }
}

async function remove() {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm(`确定删除日志「${detail.value.file.fileName}」吗？原始文件与诊断结果会一并删除。`, '删除日志', { type: 'warning' })
  } catch {
    return
  }
  await api.delete(`/logs/${detail.value.file.id}`)
  ElMessage.success('日志已删除')
  backToInstance()
}
</script>

<template>
  <div class="page-container" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/instances' }">我的实例</el-breadcrumb-item>
      <el-breadcrumb-item v-if="detail" :to="{ path: `/instances/${detail.file.instanceId}`, query: { tab: 'logs' } }">实例工作台</el-breadcrumb-item>
      <el-breadcrumb-item>日志诊断</el-breadcrumb-item>
    </el-breadcrumb>

    <template v-if="detail">
      <div class="vp-card head-card">
        <div class="head-left">
          <div class="log-icon"><el-icon :size="28"><Document /></el-icon></div>
          <div>
            <div class="head-title">
              <h1>{{ detail.file.fileName }}</h1>
              <el-tag size="small" :type="detail.file.logType === 'PRECHECK' ? 'primary' : 'info'" effect="light" round>{{ logTypeLabel(detail.file.logType) }}</el-tag>
              <el-tag size="small" :type="parseStatusMeta(detail.file.parseStatus).type" effect="light">{{ parseStatusMeta(detail.file.parseStatus).text }}</el-tag>
            </div>
            <div class="head-sub">
              <span>{{ formatBytes(detail.file.size) }}</span>
              <span>上传/生成于 {{ formatDate(detail.file.createdAt) }}</span>
              <span>日志编号 #{{ detail.file.id }}</span>
              <span v-if="detail.file.parseMessage" class="parse-msg">{{ detail.file.parseMessage }}</span>
            </div>
          </div>
        </div>
        <div class="head-actions">
          <el-button round plain @click="backToInstance"><el-icon><Back /></el-icon> 返回工作台</el-button>
          <el-button round plain :loading="downloading" @click="download"><el-icon><Download /></el-icon> 下载原始日志</el-button>
          <el-button round plain type="danger" @click="remove"><el-icon><Delete /></el-icon> 删除</el-button>
        </div>
      </div>

      <div class="summary-grid">
        <div class="vp-card sum-card">
          <div class="sum-label">需关注问题</div>
          <div class="sum-value">{{ detail.issues.length }} <small>项</small></div>
        </div>
        <div class="vp-card sum-card">
          <div class="sum-label"><span class="dot red"></span>错误</div>
          <div class="sum-value err">{{ errors.length }} <small>项</small></div>
        </div>
        <div class="vp-card sum-card">
          <div class="sum-label"><span class="dot amber"></span>警告</div>
          <div class="sum-value warn">{{ warns.length }} <small>项</small></div>
        </div>
        <div class="vp-card sum-card">
          <div class="sum-label">诊断引擎</div>
          <div class="sum-value rule">规则匹配 <small>R001–R009</small></div>
        </div>
      </div>

      <div class="log-layout">
        <div class="issues-col">
          <div class="vp-card block">
            <div class="block-head">
              <h3 class="block-title"><el-icon><FirstAidKit /></el-icon> 诊断结果</h3>
              <span class="muted" style="font-size: 12.5px">按日志行号顺序展示，每行最多命中一条最具体规则</span>
            </div>
            <div v-if="detail.issues.length === 0" class="no-issue">
              <div class="no-issue-icon"><el-icon :size="38"><CircleCheckFilled /></el-icon></div>
              <h4>未发现明显错误或警告</h4>
              <p>
                {{ detail.file.parseMessage || '规则引擎未在这份日志中匹配到已知故障模式。' }}
                如果启动仍然异常，请确认上传的是完整的启动日志（可尝试开启 debug 级别后重新获取），或检查实例的启动预检结果与文件校验。
              </p>
            </div>
            <div v-for="issue in detail.issues" :key="issue.id ?? issue.lineNo" class="issue-card" :class="severityMeta(issue).cls">
              <div class="issue-top">
                <div class="issue-badge">
                  <el-icon v-if="issue.severity === 'ERROR'"><CircleCloseFilled /></el-icon>
                  <el-icon v-else><WarningFilled /></el-icon>
                  {{ severityMeta(issue).label }}
                </div>
                <div class="issue-title">{{ issue.title }}</div>
                <div class="issue-meta">
                  <span class="line-pill">第 {{ issue.lineNo }} 行</span>
                  <span class="rule-pill">{{ issue.ruleCode }}</span>
                </div>
              </div>
              <pre class="issue-line">{{ issue.detail }}</pre>
              <div class="suggestion">
                <el-icon><Opportunity /></el-icon>
                <div><b>建议：</b>{{ issue.suggestion || '请结合上下文进一步排查。' }}</div>
              </div>
            </div>
          </div>
        </div>

        <div class="preview-col">
          <div class="vp-card block preview-card">
            <div class="block-head">
              <h3 class="block-title"><el-icon><Tickets /></el-icon> 原始日志预览</h3>
              <span class="muted" style="font-size: 12px">最多预览前 30000 个字符</span>
            </div>
            <div v-if="detail.preview" class="preview-wrap">
              <pre class="code-block log-preview">{{ detail.preview }}</pre>
            </div>
            <div v-else class="muted" style="font-size: 13px; padding: 20px 0">原始内容暂时无法预览，请点击上方「下载原始日志」查看。</div>
          </div>
        </div>
      </div>
    </template>

    <div v-else-if="!loading" class="vp-card empty-box">
      <el-empty description="日志不存在、已过期清理，或你无权查看">
        <el-button type="primary" @click="router.push('/instances')">返回我的实例</el-button>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.crumb { margin-bottom: 16px; }
.head-card {
  padding: 20px 24px; display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; margin-bottom: 16px;
  background: radial-gradient(480px 200px at 96% 0%, rgba(19, 184, 166, 0.1), transparent 70%), #fff;
}
.head-left { display: flex; align-items: center; gap: 14px; min-width: 0; }
.log-icon {
  width: 52px; height: 52px; border-radius: 14px; flex-shrink: 0; color: #fff;
  background: linear-gradient(135deg, #0e9f8e, #13b8a6); display: flex; align-items: center; justify-content: center;
  box-shadow: 0 10px 22px rgba(14, 159, 142, 0.24);
}
.head-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.head-title h1 { margin: 0 4px 0 0; font-size: 21px; word-break: break-all; }
.head-sub { display: flex; flex-wrap: wrap; gap: 8px 16px; margin-top: 7px; font-size: 12.8px; color: #5b6d86; }
.parse-msg { color: #2f5a97; font-weight: 600; }
.head-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.head-actions .el-button + .el-button { margin-left: 0; }
.summary-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 14px; margin-bottom: 16px; }
.sum-card { padding: 16px 20px; }
.sum-label { font-size: 12.5px; color: var(--vp-muted); margin-bottom: 6px; display: flex; align-items: center; gap: 6px; }
.sum-value { font-size: 24px; font-weight: 800; color: #0f2744; }
.sum-value small { font-size: 13px; font-weight: 500; color: var(--vp-muted); }
.sum-value.err { color: #c73737; }
.sum-value.warn { color: #c9810f; }
.sum-value.rule { font-size: 18px; padding-top: 3px; }
.dot { width: 8px; height: 8px; border-radius: 50%; display: inline-block; }
.dot.red { background: #d64545; }
.dot.amber { background: #e08c16; }
.log-layout { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr); gap: 16px; align-items: start; }
.block { padding: 20px 22px; }
.block-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
.block-title { display: flex; align-items: center; gap: 8px; margin: 0; font-size: 16px; }
.block-title .el-icon { color: var(--vp-primary); }
.no-issue { text-align: center; padding: 30px 18px; }
.no-issue-icon { color: #13a37f; margin-bottom: 8px; }
.no-issue h4 { margin: 0 0 8px; font-size: 17px; color: #0d6e56; }
.no-issue p { margin: 0 auto; max-width: 480px; color: #60738d; font-size: 13px; line-height: 1.85; }
.issue-card { border: 1px solid #e7eef7; border-left: 4px solid #c9810f; border-radius: 11px; padding: 13px 15px; background: #fff; margin-bottom: 12px; }
.issue-card.error { border-left-color: #d64545; }
.issue-card:last-child { margin-bottom: 0; }
.issue-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 9px; }
.issue-badge { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; font-weight: 700; padding: 2px 8px; border-radius: 999px; background: #fff4e2; color: #a56408; }
.issue-card.error .issue-badge { background: #ffecec; color: #b42323; }
.issue-title { font-size: 14px; font-weight: 700; color: #1e3350; }
.issue-meta { margin-left: auto; display: inline-flex; gap: 6px; }
.line-pill, .rule-pill { font-family: "Cascadia Code", Consolas, monospace; font-size: 11px; padding: 2px 7px; border-radius: 6px; }
.line-pill { background: #eef4ff; color: #2458aa; }
.rule-pill { background: #f1f4f8; color: #677b96; }
.issue-line { margin: 0 0 10px; background: #0f1b2d; color: #dbe7ff; border-radius: 8px; padding: 9px 11px; font-family: "Cascadia Code", Consolas, monospace; font-size: 11.8px; line-height: 1.65; white-space: pre-wrap; word-break: break-all; max-height: 150px; overflow: auto; }
.suggestion { display: flex; gap: 7px; align-items: flex-start; background: #f3f9ff; border: 1px solid #dceafa; border-radius: 8px; padding: 8px 11px; font-size: 12.8px; color: #365472; line-height: 1.7; }
.suggestion .el-icon { color: #2f7df6; margin-top: 2px; flex-shrink: 0; }
.preview-card { position: sticky; top: 88px; }
.preview-wrap { border-radius: 11px; overflow: hidden; }
.log-preview { margin: 0; max-height: 620px; overflow: auto; font-size: 12px; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }
@media (max-width: 1020px) {
  .log-layout { grid-template-columns: 1fr; }
  .preview-card { position: static; }
}
</style>
