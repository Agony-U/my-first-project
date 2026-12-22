<script setup lang="ts" generic="T extends { id: number }, F extends Record<string, any>">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import type { CrudApi, CrudColumn, FormField, FormFieldOption } from '@/types/crud'

const props = withDefaults(
  defineProps<{
    /** 实体名称，用于按钮/对话框标题/删除确认文案，如「学院」。 */
    title: string
    columns: CrudColumn<T>[]
    formFields: FormField[]
    api: CrudApi<T, F>
    searchPlaceholder?: string
    /** 操作列宽度；使用 row-actions 插槽追加按钮时可调大。 */
    actionWidth?: number
  }>(),
  { searchPlaceholder: '输入关键词搜索', actionWidth: 150 },
)

// ---- 列表 / 分页 / 搜索 ----
const rows = ref<T[]>([])
const loading = ref(false)
const page = ref(1)
const size = ref(10)
const total = ref(0)
const keyword = ref('')
// 请求序号：丢弃乱序返回的旧响应，避免快速搜索/翻页时旧数据覆盖新数据
let reqSeq = 0

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const data = await props.api.list({
      page: page.value,
      size: size.value,
      keyword: keyword.value.trim() || undefined,
    })
    if (seq !== reqSeq) {
      return
    }
    rows.value = data.records
    total.value = data.total
  } catch {
    // 错误提示已由 http 拦截器统一弹出
  } finally {
    if (seq === reqSeq) {
      loading.value = false
    }
  }
}

function search() {
  page.value = 1
  void load()
}

function resetSearch() {
  keyword.value = ''
  search()
}

function onSizeChange() {
  page.value = 1
  void load()
}

onMounted(load)

// ---- 新增 / 编辑对话框 ----
const dialogVisible = ref(false)
const mode = ref<'create' | 'edit'>('create')
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const formModel = ref<Record<string, any>>({})
// 上一次表单快照：用于识别哪个字段变化，触发关联字段联动校验
let prevModel: Record<string, any> = {}
// 正在编辑的行（新增时为 null）：供 disabledOnEdit / 动态 tip 判断
const editingRow = ref<Record<string, any> | null>(null)

function initialValue(field: FormField): unknown {
  if (field.defaultValue !== undefined) {
    return field.defaultValue
  }
  switch (field.type) {
    case 'number':
      return 0
    case 'select':
    case 'radio':
      return null
    case 'switch':
      return 0
    default:
      return ''
  }
}

function openCreate() {
  mode.value = 'create'
  editingId.value = null
  editingRow.value = null
  formModel.value = Object.fromEntries(props.formFields.map((f) => [f.prop, initialValue(f)]))
  prevModel = { ...formModel.value }
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: T) {
  mode.value = 'edit'
  editingId.value = row.id
  const record = row as Record<string, any>
  editingRow.value = record
  formModel.value = Object.fromEntries(
    props.formFields.map((f) => [f.prop, record[f.prop] ?? initialValue(f)]),
  )
  prevModel = { ...formModel.value }
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

function fieldOptions(field: FormField): FormFieldOption[] {
  if (!field.options) {
    return []
  }
  return typeof field.options === 'function' ? field.options() : field.options
}

// 编辑态按字段配置禁用（如已有选课记录的教学班锁定课程/教师/学期）
function fieldDisabled(field: FormField): boolean {
  if (mode.value !== 'edit' || !field.disabledOnEdit) {
    return false
  }
  const rule = field.disabledOnEdit
  return typeof rule === 'function' ? rule(formModel.value, editingRow.value) : rule
}

// 字段提示：支持静态文案或随当前编辑行变化的动态文案
function fieldTip(field: FormField): string | undefined {
  return typeof field.tip === 'function' ? field.tip(formModel.value, editingRow.value) : field.tip
}

function rulesFor(field: FormField): FormItemRule[] {
  const rules: FormItemRule[] = []
  if (field.required) {
    const selectLike = ['select', 'radio', 'date', 'datetime'].includes(field.type ?? '')
    rules.push({
      required: true,
      message: `${selectLike ? '请选择' : '请输入'}${field.label}`,
      trigger: field.type === 'input' || !field.type ? 'blur' : 'change',
    })
  }
  if (field.rules) {
    rules.push(...field.rules)
  }
  if (field.validator) {
    rules.push({
      validator: (_rule, value, callback) => {
        const message = field.validator!(value, formModel.value)
        if (message) {
          callback(new Error(message))
        } else {
          callback()
        }
      },
      trigger: ['blur', 'change'],
    })
  }
  return rules
}

const formRules = computed<FormRules>(() =>
  Object.fromEntries(props.formFields.map((f) => [f.prop, rulesFor(f)])),
)

// 跨字段联动校验：如课程权重任一变化时，立即重验其余权重项（和=100 即时提示）
watch(
  formModel,
  (model) => {
    if (!dialogVisible.value) {
      return
    }
    const targets = new Set<string>()
    for (const field of props.formFields) {
      if (field.relatedProps?.length && model[field.prop] !== prevModel[field.prop]) {
        field.relatedProps.forEach((p) => targets.add(p))
      }
    }
    prevModel = { ...model }
    if (targets.size > 0) {
      formRef.value?.validateField([...targets]).catch(() => {})
    }
  },
  { deep: true },
)

async function submit() {
  const formEl = formRef.value
  if (!formEl) {
    return
  }
  try {
    await formEl.validate()
  } catch {
    // 校验未通过，错误提示已显示在对应表单项
    return
  }
  submitting.value = true
  try {
    const dto = { ...formModel.value } as F
    // 可选日期/时间字段空串归一为 null，避免把 '' 提交给后端 LocalDateTime
    for (const f of props.formFields) {
      if ((f.type === 'date' || f.type === 'datetime') && (dto as Record<string, any>)[f.prop] === '') {
        (dto as Record<string, any>)[f.prop] = null
      }
    }
    if (mode.value === 'create') {
      await props.api.create(dto)
      ElMessage.success('新增成功')
    } else if (editingId.value !== null) {
      await props.api.update(editingId.value, dto)
      ElMessage.success('保存成功')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 业务错误（如「代码已存在」）已由 http 拦截器透传中文提示
  } finally {
    submitting.value = false
  }
}

// ---- 删除确认 ----
async function remove(row: T) {
  const record = row as Record<string, any>
  const label = String(record.name ?? record.code ?? `#${row.id}`)
  try {
    await ElMessageBox.confirm(`确定删除${props.title}「${label}」吗？删除后不可恢复。`, '删除确认', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return // 用户取消
  }
  try {
    await props.api.remove(row.id)
    ElMessage.success('删除成功')
    // 当前页删空时回退一页，避免停在空页
    if (rows.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await load()
  } catch {
    // 拦截器已提示（如存在关联数据无法删除）
  }
}
</script>

<template>
  <div class="crud-table">
    <div class="toolbar">
      <div class="toolbar-search">
        <el-input
          v-model="keyword"
          :placeholder="searchPlaceholder"
          clearable
          class="search-input"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button type="primary" :icon="Search" @click="search">搜索</el-button>
        <el-button @click="resetSearch">重置</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增{{ title }}</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
      <el-table-column
        v-for="col in columns"
        :key="col.prop"
        :prop="col.prop"
        :label="col.label"
        :width="col.width"
        :min-width="col.minWidth"
        show-overflow-tooltip
        :formatter="col.formatter"
      />
      <el-table-column label="操作" :width="actionWidth" fixed="right">
        <template #default="{ row }">
          <slot name="row-actions" :row="row" />
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无数据" :image-size="80" />
      </template>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        background
        @current-change="load"
        @size-change="onSizeChange"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="(mode === 'create' ? '新增' : '编辑') + title"
      width="min(560px, 92vw)"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-form ref="formRef" :model="formModel" :rules="formRules" label-width="110px">
        <el-form-item
          v-for="field in formFields"
          :key="field.prop"
          :label="field.label"
          :prop="field.prop"
        >
          <el-input-number
            v-if="field.type === 'number'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            :min="field.min"
            :max="field.max"
            :precision="field.precision"
            :step="field.step ?? 1"
            controls-position="right"
            class="number-input"
          />
          <el-select
            v-else-if="field.type === 'select'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            :placeholder="field.placeholder ?? '请选择' + field.label"
            clearable
            filterable
            class="select-input"
          >
            <el-option
              v-for="opt in fieldOptions(field)"
              :key="String(opt.value)"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
          <el-radio-group
            v-else-if="field.type === 'radio'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
          >
            <el-radio
              v-for="opt in fieldOptions(field)"
              :key="String(opt.value)"
              :value="opt.value"
            >
              {{ opt.label }}
            </el-radio>
          </el-radio-group>
          <el-date-picker
            v-else-if="field.type === 'date'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            type="date"
            value-format="YYYY-MM-DD"
            :placeholder="field.placeholder ?? '请选择日期'"
            class="date-input"
          />
          <el-date-picker
            v-else-if="field.type === 'datetime'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            :placeholder="field.placeholder ?? '请选择时间'"
            class="date-input"
          />
          <el-switch
            v-else-if="field.type === 'switch'"
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            :active-value="1"
            :inactive-value="0"
            active-text="是"
            inactive-text="否"
          />
          <el-input
            v-else
            v-model="formModel[field.prop]"
            :disabled="fieldDisabled(field)"
            :placeholder="field.placeholder ?? '请输入' + field.label"
            :maxlength="field.maxlength"
            clearable
          />
          <div v-if="fieldTip(field)" class="form-tip">{{ fieldTip(field) }}</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 列表整体放入白卡，与仪表盘/首页的卡片语言保持一致 */
.crud-table {
  padding: 18px 20px 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.toolbar-search {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.search-input {
  width: 240px;
  max-width: 100%;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
  overflow-x: auto;
}

.number-input {
  width: 180px;
}

.select-input,
.date-input {
  width: 100%;
}

.form-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

@media (max-width: 768px) {
  .crud-table {
    padding: 14px 12px;
  }
}

@media (max-width: 576px) {
  .pagination-bar {
    justify-content: center;
  }

  .toolbar-search {
    flex: 1 1 100%;
  }

  .search-input {
    flex: 1 1 160px;
    width: auto;
    min-width: 0;
  }
}
</style>
