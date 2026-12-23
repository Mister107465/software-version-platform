<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { DEP_CATEGORY_LABELS, type DepPackage, type PageResult } from '@/types'

const router = useRouter()
const auth = useAuthStore()
const canWrite = computed(() => auth.has('dep:write'))
const loading = ref(false)
const list = ref<DepPackage[]>([])
const total = ref(0)
const query = reactive({ keyword: '', category: '', pageNum: 1, pageSize: 10 })
const categoryOptions = Object.entries(DEP_CATEGORY_LABELS).map(([value, label]) => ({ value, label }))
const dialog = reactive({ visible: false, editing: null as DepPackage | null, saving: false })
const form = reactive({
  namespace: '', name: '', displayName: '', category: 'LIB', description: '', homepage: '', license: '', status: 'ACTIVE'
})

async function load() {
  loading.value = true
  try {
    const data = await api.get<PageResult<DepPackage>>('/admin/dep-packages', {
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

function openCreate() {
  dialog.editing = null
  Object.assign(form, { namespace: '', name: '', displayName: '', category: 'LIB', description: '', homepage: '', license: '', status: 'ACTIVE' })
  dialog.visible = true
}

function openEdit(row: DepPackage) {
  dialog.editing = row
  Object.assign(form, {
    namespace: row.namespace, name: row.name, displayName: row.displayName || '', category: row.category,
    description: row.description || '', homepage: row.homepage || '', license: row.license || '', status: row.status
  })
  dialog.visible = true
}

async function save() {
  if (!/^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/.test(form.namespace) || !/^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/.test(form.name)) {
    ElMessage.warning('命名空间与依赖名需为 1-64 位字母、数字、点、短横线或下划线')
    return
  }
  dialog.saving = true
  try {
    if (dialog.editing) {
      await api.put(`/admin/dep-packages/${dialog.editing.id}`, { ...form })
      ElMessage.success('依赖包已更新')
    } else {
      await api.post('/admin/dep-packages', { ...form })
      ElMessage.success('依赖包已创建，请进入管理版本添加版本与文件')
    }
    dialog.visible = false
    await load()
  } finally {
    dialog.saving = false
  }
}

function categoryLabel(category: string) {
  return DEP_CATEGORY_LABELS[category] || category
}

onMounted(load)
</script>

<template>
  <div class="vp-card panel">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索坐标、名称、描述" clearable style="width: 240px" @keyup.enter="search" />
      <el-select v-model="query.category" placeholder="全部分类" clearable style="width: 140px">
        <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-button type="primary" @click="search"><el-icon><Search /></el-icon> 查询</el-button>
      <el-button @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button v-if="canWrite" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建依赖包</el-button>
    </div>
    <el-table v-loading="loading" :data="list" stripe>
      <el-table-column label="依赖坐标" min-width="240">
        <template #default="{ row }">
          <div class="coord">{{ row.namespace }}:{{ row.name }}</div>
          <div class="muted" style="font-size: 12.5px">{{ row.displayName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="分类" width="100">
        <template #default="{ row }">
          <el-tag size="small" effect="plain" round>{{ categoryLabel(row.category) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="description" label="说明" min-width="260" show-overflow-tooltip />
      <el-table-column label="许可证" width="120">
        <template #default="{ row }">{{ row.license || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">{{ row.status === 'ACTIVE' ? '启用' : '已归档' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push(`/admin/dependencies/${row.id}`)">管理版本</el-button>
          <el-button v-if="canWrite" link type="primary" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="pager">
      <el-pagination background layout="total, sizes, prev, pager, next" :total="total"
                     v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
                     :page-sizes="[10, 20, 50]" @current-change="load" @size-change="search" />
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑依赖包' : '新建依赖包'" width="640px">
      <el-form label-position="top">
        <div class="two-col">
          <el-form-item label="命名空间 namespace" required>
            <el-input v-model="form.namespace" placeholder="如 org.yunfan" maxlength="64" />
          </el-form-item>
          <el-form-item label="依赖名 name" required>
            <el-input v-model="form.name" placeholder="如 core-lib" maxlength="64" />
          </el-form-item>
        </div>
        <div class="two-col">
          <el-form-item label="显示名称">
            <el-input v-model="form.displayName" placeholder="如 核心基础库" maxlength="128" />
          </el-form-item>
          <el-form-item label="分类">
            <el-select v-model="form.category" style="width: 100%">
              <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
        </div>
        <div class="two-col">
          <el-form-item label="许可证">
            <el-input v-model="form.license" placeholder="如 MIT / Apache-2.0" maxlength="128" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="启用" value="ACTIVE" />
              <el-option label="已归档" value="ARCHIVED" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="项目主页">
          <el-input v-model="form.homepage" placeholder="https://..." maxlength="512" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="5000" />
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
.coord { font-family: "Cascadia Code", Consolas, monospace; font-size: 13.5px; font-weight: 700; color: #0f2744; word-break: break-all; }
.pager { display: flex; justify-content: flex-end; margin-top: 18px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
@media (max-width: 600px) { .two-col { grid-template-columns: 1fr; } }
</style>
