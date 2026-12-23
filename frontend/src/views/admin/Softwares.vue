<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { SOFTWARE_CATEGORY_LABELS, VERSION_STATUS_LABELS, type SoftwareVO } from '@/types'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const list = ref<SoftwareVO[]>([])
const query = reactive({ keyword: '', category: '' })
const canWrite = computed(() => auth.has('version:write'))
const dialog = reactive({ visible: false, editing: null as SoftwareVO | null, saving: false })
const form = reactive({
  code: '', name: '', summary: '', description: '', iconUrl: '', category: 'GAME_CLIENT', status: 'ACTIVE'
})
const categoryOptions = Object.entries(SOFTWARE_CATEGORY_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  loading.value = true
  try {
    list.value = await api.get<SoftwareVO[]>('/admin/softwares', {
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

function openCreate() {
  dialog.editing = null
  Object.assign(form, { code: '', name: '', summary: '', description: '', iconUrl: '', category: 'GAME_CLIENT', status: 'ACTIVE' })
  dialog.visible = true
}

function openEdit(row: SoftwareVO) {
  dialog.editing = row
  Object.assign(form, {
    code: row.code, name: row.name, summary: row.summary || '', description: row.description || '',
    iconUrl: row.iconUrl || '', category: row.category || 'GAME_CLIENT', status: row.status || 'ACTIVE'
  })
  dialog.visible = true
}

async function save() {
  if (!/^[a-z0-9][a-z0-9_-]{1,63}$/.test(form.code)) {
    ElMessage.warning('软件编码需为 2-64 位小写字母、数字、短横线或下划线')
    return
  }
  if (!form.name.trim()) {
    ElMessage.warning('请填写软件名称')
    return
  }
  dialog.saving = true
  try {
    if (dialog.editing) {
      await api.put(`/admin/softwares/${dialog.editing.id}`, { ...form })
      ElMessage.success('软件信息已更新')
    } else {
      await api.post('/admin/softwares', { ...form })
      ElMessage.success('软件已创建')
    }
    dialog.visible = false
    await load()
  } finally {
    dialog.saving = false
  }
}

function statusTag(status: string) {
  return status === 'ACTIVE' ? 'success' : 'info'
}

function categoryLabel(category: string) {
  return SOFTWARE_CATEGORY_LABELS[category] || category
}

onMounted(load)
</script>

<template>
  <div class="vp-card panel">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索名称、编码、简介" clearable style="width: 230px" @keyup.enter="load" />
      <el-select v-model="query.category" placeholder="全部分类" clearable style="width: 150px">
        <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-button type="primary" @click="load"><el-icon><Search /></el-icon> 查询</el-button>
      <el-button @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button v-if="canWrite" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建软件</el-button>
    </div>
    <el-table v-loading="loading" :data="list" stripe>
      <el-table-column label="软件" min-width="230">
        <template #default="{ row }">
          <div class="soft-cell">
            <span class="soft-avatar">{{ row.name.slice(0, 1) }}</span>
            <div>
              <b>{{ row.name }}</b>
              <div class="mono muted" style="font-size: 11.5px">{{ row.code }}</div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="分类" width="120">
        <template #default="{ row }">
          <el-tag size="small" effect="plain" round>{{ categoryLabel(row.category) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="summary" label="简介" min-width="230" show-overflow-tooltip />
      <el-table-column label="最新稳定版" width="130">
        <template #default="{ row }">
          <span v-if="row.latestVersion" class="latest">v{{ row.latestVersion }}</span>
          <span v-else class="muted">未发布</span>
        </template>
      </el-table-column>
      <el-table-column prop="versionCount" label="版本数" width="80" align="center" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)" size="small">{{ row.status === 'ACTIVE' ? '上架中' : '已归档' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push(`/admin/softwares/${row.id}/versions`)">管理版本</el-button>
          <el-button v-if="canWrite" link type="primary" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="!loading && list.length === 0" class="empty-box">暂无软件，点击右上角新建</div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑软件' : '新建软件'" width="640px">
      <el-form label-position="top">
        <div class="two-col">
          <el-form-item label="软件编码（唯一，小写字母/数字/-/_）" required>
            <el-input v-model="form.code" placeholder="如 dream-client" maxlength="64" />
          </el-form-item>
          <el-form-item label="软件名称" required>
            <el-input v-model="form.name" placeholder="展示名称" maxlength="128" />
          </el-form-item>
        </div>
        <div class="two-col">
          <el-form-item label="分类">
            <el-select v-model="form.category" style="width: 100%">
              <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="上架中（公开展示）" value="ACTIVE" />
              <el-option label="已归档（前台隐藏）" value="ARCHIVED" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="一句话简介">
          <el-input v-model="form.summary" maxlength="255" show-word-limit placeholder="展示在软件卡片上的简介" />
        </el-form-item>
        <el-form-item label="图标地址（选填）">
          <el-input v-model="form.iconUrl" maxlength="512" placeholder="https://... 图片地址" />
        </el-form-item>
        <el-form-item label="详细介绍（支持 Markdown）">
          <el-input v-model="form.description" type="textarea" :rows="5" maxlength="20000" placeholder="软件介绍、特性说明等" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.panel { padding: 20px 22px; }
.soft-cell { display: flex; align-items: center; gap: 10px; }
.soft-avatar {
  width: 36px; height: 36px; border-radius: 10px; flex-shrink: 0;
  background: linear-gradient(135deg, #1f6feb, #13b8a6); color: #fff;
  font-weight: 800; display: inline-flex; align-items: center; justify-content: center;
}
.latest { color: #0e8a7a; font-weight: 700; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
@media (max-width: 600px) { .two-col { grid-template-columns: 1fr; } }
</style>

