<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import MarkdownView from '@/components/MarkdownView.vue'
import {
  CHANNEL_LABELS, type SoftwareVersion, type SoftwareVO
} from '@/types'
import { formatDate } from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const versions = ref<SoftwareVersion[]>([])
const softwares = ref<SoftwareVO[]>([])
const dialog = reactive({ visible: false, saving: false, version: null as SoftwareVersion | null, approved: true, comment: '' })

const softwareMap = computed(() => {
  const map: Record<number, SoftwareVO> = {}
  softwares.value.forEach((s) => { map[s.id] = s })
  return map
})

async function load() {
  loading.value = true
  try {
    const [vs, sw] = await Promise.all([
      api.get<SoftwareVersion[]>('/admin/versions', { params: { status: 'PENDING' } }),
      api.get<SoftwareVO[]>('/admin/softwares')
    ])
    versions.value = vs
    softwares.value = sw
  } finally {
    loading.value = false
  }
}

function openReview(row: SoftwareVersion) {
  dialog.version = row
  dialog.approved = true
  dialog.comment = ''
  dialog.visible = true
}

async function submit() {
  if (!dialog.version) return
  if (!dialog.approved && !dialog.comment.trim()) {
    ElMessage.warning('驳回时请填写审核意见')
    return
  }
  dialog.saving = true
  try {
    await api.post(`/admin/versions/${dialog.version.id}/review`, {
      approved: dialog.approved,
      comment: dialog.comment || null
    })
    ElMessage.success(dialog.approved ? '审核通过，等待发布' : '已驳回至草稿')
    dialog.visible = false
    await load()
  } finally {
    dialog.saving = false
  }
}

function channelTag(channel: string) {
  return channel === 'STABLE' ? 'success' : channel === 'BETA' ? 'warning' : 'info'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="vp-card info-banner">
      <div class="banner-icon"><el-icon :size="22"><Stamp /></el-icon></div>
      <div>
        <b>审核工作台</b>
        <p>这里列出所有已提交、等待审核的版本草稿。审核通过后进入「待发布」状态，由具备发布权限的角色正式上线；驳回则退回草稿并保留意见。</p>
      </div>
      <el-button plain round @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </div>

    <div class="vp-card panel">
      <div class="toolbar">
        <b style="font-size: 15px">待审核版本</b>
        <el-tag type="warning" effect="light" round>{{ versions.length }} 个</el-tag>
        <div class="spacer"></div>
        <span class="muted" style="font-size: 12.5px">审核前建议先查看详情中的文件哈希与依赖声明</span>
      </div>
      <el-table v-loading="loading" :data="versions" stripe>
        <el-table-column label="软件" min-width="180">
          <template #default="{ row }">
            <b>{{ softwareMap[row.softwareId]?.name || ('软件 #' + row.softwareId) }}</b>
            <div class="mono muted" style="font-size: 11.5px">{{ softwareMap[row.softwareId]?.code }}</div>
          </template>
        </el-table-column>
        <el-table-column label="版本" min-width="140">
          <template #default="{ row }"><span class="ver">v{{ row.versionNo }}</span></template>
        </el-table-column>
        <el-table-column label="通道" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="channelTag(row.channel)" effect="light" round>{{ CHANNEL_LABELS[row.channel] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="计划发布日期" width="125">
          <template #default="{ row }">{{ row.releaseDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="170">
          <template #default="{ row }">{{ formatDate(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/admin/versions/${row.id}/edit`)">查看详情</el-button>
            <el-button v-if="auth.has('version:review')" type="warning" size="small" round @click="openReview(row)">开始审核</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && versions.length === 0" class="empty-box">
        <el-empty description="太棒了，当前没有待审核的版本" :image-size="90" />
      </div>
    </div>

    <el-dialog v-model="dialog.visible" title="审核版本" width="600px">
      <template v-if="dialog.version">
        <div class="review-title">
          <b>{{ softwareMap[dialog.version.softwareId]?.name }} v{{ dialog.version.versionNo }}</b>
          <el-tag size="small" :type="channelTag(dialog.version.channel)" effect="light" round>{{ CHANNEL_LABELS[dialog.version.channel] }}</el-tag>
        </div>
        <div v-if="dialog.version.releaseNotes" class="review-notes">
          <div class="notes-label">更新日志</div>
          <MarkdownView :content="dialog.version.releaseNotes" />
        </div>
        <el-form label-position="top">
          <el-form-item label="审核结论">
            <el-radio-group v-model="dialog.approved">
              <el-radio :value="true">通过（进入待发布）</el-radio>
              <el-radio :value="false">驳回（退回草稿）</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item :label="dialog.approved ? '审核意见（选填）' : '驳回原因（必填）'">
            <el-input v-model="dialog.comment" type="textarea" :rows="3" maxlength="1000" show-word-limit
                      :placeholder="dialog.approved ? '可以写补充说明' : '请说明需要发布者修改的问题'" />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button :type="dialog.approved ? 'primary' : 'danger'" :loading="dialog.saving" @click="submit">
          {{ dialog.approved ? '通过审核' : '驳回至草稿' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.info-banner {
  padding: 18px 22px;
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 18px;
  background:
    radial-gradient(420px 180px at 96% 0%, rgba(245, 158, 11, 0.12), transparent 70%),
    #fff;
}
.banner-icon {
  width: 44px; height: 44px; border-radius: 13px; flex-shrink: 0;
  background: #fff4df; color: #c47a08; display: flex; align-items: center; justify-content: center;
}
.info-banner b { font-size: 15px; }
.info-banner p { margin: 4px 0 0; color: #60738d; font-size: 12.8px; line-height: 1.7; flex: 1; }
.panel { padding: 20px 22px; }
.ver { font-weight: 700; font-size: 15px; color: #0d1b2f; }
.review-title { display: flex; align-items: center; gap: 8px; font-size: 16px; margin-bottom: 12px; }
.review-notes { background: #f8fafd; border: 1px solid var(--vp-border); border-radius: 10px; padding: 12px 15px; margin-bottom: 16px; max-height: 200px; overflow: auto; }
.notes-label { font-size: 12px; color: var(--vp-muted); margin-bottom: 4px; }
.review-notes :deep(.markdown-body) { font-size: 13px; }
.review-notes :deep(h2) { font-size: 15px; margin: 4px 0 8px; }
</style>
