<script setup lang="ts">
import { computed } from 'vue'
import type { ResolutionResult } from '@/types'
import { formatBytes } from '@/utils/format'

const props = defineProps<{ result: ResolutionResult | null | undefined; showTrace?: boolean; showSuggestions?: boolean }>()

const errors = computed(() => (props.result?.issues || []).filter((i) => i.level === 'ERROR'))
const warnings = computed(() => (props.result?.issues || []).filter((i) => i.level !== 'ERROR'))
</script>

<template>
  <div v-if="result" class="resolution-view">
    <div v-if="errors.length" class="issue-box error">
      <div class="issue-head"><el-icon><CircleCloseFilled /></el-icon> 发现 {{ errors.length }} 个无法解析的问题</div>
      <div v-for="(issue, idx) in errors" :key="'e' + idx" class="issue-item">
        <div class="issue-msg">{{ issue.message }}</div>
        <el-tag size="small" type="danger" effect="plain">{{ issue.code }}</el-tag>
      </div>
    </div>
    <div v-if="warnings.length" class="issue-box warn">
      <div class="issue-head"><el-icon><WarningFilled /></el-icon> {{ warnings.length }} 条提示（不影响解析通过）</div>
      <div v-for="(issue, idx) in warnings" :key="'w' + idx" class="issue-item">
        <div class="issue-msg">{{ issue.message }}</div>
        <el-tag size="small" type="warning" effect="plain">{{ issue.code }}</el-tag>
      </div>
    </div>

    <template v-if="result.success">
      <div class="result-summary">
        <el-tag type="success" effect="dark" round><el-icon style="margin-right: 4px"><CircleCheck /></el-icon>解析成功</el-tag>
        <span>共锁定 <b>{{ result.resolved.length }}</b> 个依赖</span>
        <span v-if="result.suggestions.length" class="muted">另有 {{ result.suggestions.length }} 个可选依赖建议</span>
      </div>

      <el-table :data="result.resolved" size="default" empty-text="该版本没有必选依赖">
        <el-table-column type="index" label="#" width="52" align="center" />
        <el-table-column label="依赖包" min-width="220">
          <template #default="{ row }">
            <div class="dep-main">{{ row.namespace }}:{{ row.packageName }}</div>
            <div class="dep-sub">{{ row.displayName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="选中版本" width="120">
          <template #default="{ row }"><span class="ver-badge">v{{ row.version }}</span></template>
        </el-table-column>
        <el-table-column label="来源" width="130">
          <template #default="{ row }">
            <el-tag v-if="row.manual" size="small" type="warning" effect="dark" round>手动选择</el-tag>
            <el-tag v-else-if="row.direct" size="small" type="primary" effect="light" round>直接依赖</el-tag>
            <el-tag v-else size="small" type="info" effect="plain" round>传递依赖</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="制品文件" min-width="190">
          <template #default="{ row }">
            <span v-if="row.fileName" class="file-cell">{{ row.fileName }}<small>（{{ formatBytes(row.fileSize) }}）</small></span>
            <el-tag v-else size="small" type="warning" effect="light">缺少文件</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="showSuggestions !== false && result.suggestions.length" class="suggest-box">
        <div class="suggest-title"><el-icon><Star /></el-icon> 可选依赖建议（不会自动安装，可在实例中手动添加）</div>
        <div v-for="(s, idx) in result.suggestions" :key="'s' + idx" class="suggest-row">
          <span class="dep-main">{{ s.namespace }}:{{ s.packageName }}</span>
          <span class="ver-badge">v{{ s.version }}</span>
          <span class="mono range-text">{{ s.versionRange }}</span>
          <span class="muted by-text">由 {{ s.requiredBy }} 建议</span>
        </div>
      </div>

      <el-collapse v-if="showTrace && result.constraintTrace.length" class="trace-collapse">
        <el-collapse-item :title="`查看约束来源（${result.constraintTrace.length} 个依赖包）`" name="trace">
          <div v-for="t in result.constraintTrace" :key="t.packageCoordinate" class="trace-row">
            <div class="trace-coord">{{ t.packageCoordinate }}</div>
            <ul>
              <li v-for="(c, idx) in t.constraints" :key="idx" class="mono">{{ c }}</li>
            </ul>
          </div>
        </el-collapse-item>
      </el-collapse>
    </template>
    <div v-else class="fail-hint">
      解析未通过：请根据上面的冲突信息调整依赖范围或手动选择；平台采用“满足全部约束的最高已发布版本”策略，不会自动降级绕过冲突。
    </div>
  </div>
</template>

<style scoped>
.issue-box {
  border-radius: 11px;
  padding: 12px 15px;
  margin-bottom: 12px;
  border: 1px solid transparent;
}
.issue-box.error { background: #fff3f3; border-color: #ffd1d1; }
.issue-box.warn { background: #fff9ec; border-color: #ffe3b3; }
.issue-head {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 700;
  font-size: 13.5px;
  margin-bottom: 6px;
}
.issue-box.error .issue-head { color: #b42323; }
.issue-box.warn .issue-head { color: #97600b; }
.issue-item {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  padding: 5px 0;
  border-top: 1px dashed rgba(150, 100, 50, 0.16);
}
.issue-item:first-of-type { border-top: none; }
.issue-msg { font-size: 12.8px; line-height: 1.7; color: #4a3a32; }
.result-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
  font-size: 13px;
  color: #445672;
}
.dep-main {
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 12.8px;
  font-weight: 600;
  color: #173352;
  word-break: break-all;
}
.dep-sub { font-size: 11.8px; color: var(--vp-muted); margin-top: 2px; }
.ver-badge {
  display: inline-block;
  background: #eef4ff;
  color: #2458aa;
  border-radius: 6px;
  padding: 2px 8px;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 12px;
  font-weight: 700;
}
.file-cell { font-size: 12.5px; color: #33445e; word-break: break-all; }
.file-cell small { color: var(--vp-muted); }
.suggest-box {
  margin-top: 14px;
  background: #f7fbff;
  border: 1px dashed #c9dcf5;
  border-radius: 11px;
  padding: 12px 15px;
}
.suggest-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: #2b4e7c;
  margin-bottom: 8px;
}
.suggest-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 9px;
  padding: 5px 0;
  font-size: 12.5px;
}
.range-text { background: #eef3fa; border-radius: 5px; padding: 1px 6px; font-size: 11.5px; color: #50678a; }
.by-text { font-size: 12px; }
.trace-collapse { margin-top: 14px; border-top: none; }
.trace-collapse :deep(.el-collapse-item__header) {
  border-bottom: none;
  font-size: 13px;
  color: #4b6283;
  height: 38px;
}
.trace-collapse :deep(.el-collapse-item__wrap) { border-bottom: none; }
.trace-row { padding: 4px 0 8px; font-size: 12.5px; }
.trace-coord { font-family: "Cascadia Code", Consolas, monospace; font-weight: 700; color: #1b385c; margin-bottom: 3px; }
.trace-row ul { margin: 0; padding-left: 20px; color: #556a88; line-height: 1.75; }
.fail-hint {
  font-size: 12.8px;
  color: #7b6a5a;
  background: #fbf7f2;
  border-radius: 9px;
  padding: 10px 13px;
  line-height: 1.7;
}
</style>
