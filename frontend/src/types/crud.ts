import type { FormItemRule } from 'element-plus'
import type { ListParams, PageResult } from '@/types/api'

/** CrudTable 表格列定义（对应 el-table-column 常用属性）。 */
export interface CrudColumn<T> {
  prop: string
  label: string
  width?: number | string
  minWidth?: number | string
  /** 自定义显示（如外键 id → 名称、英文枚举 → 中文）。 */
  formatter?: (row: T) => string
}

/** 下拉/单选选项。 */
export interface FormFieldOption {
  label: string
  value: string | number | boolean
}

/** CrudTable 表单字段定义。 */
export interface FormField {
  prop: string
  label: string
  /** 控件类型，默认 input。 */
  type?: 'input' | 'number' | 'select' | 'radio' | 'date' | 'datetime' | 'switch'
  required?: boolean
  placeholder?: string
  maxlength?: number
  min?: number
  max?: number
  precision?: number
  step?: number
  /** 选项；传函数可随异步加载的下拉数据更新。 */
  options?: FormFieldOption[] | (() => FormFieldOption[])
  defaultValue?: unknown
  /** 字段下方提示文字（如「初始密码 123456」）。 */
  tip?: string
  /** 追加的 el-form 校验规则。 */
  rules?: FormItemRule[]
  /** 自定义校验：返回错误文案，通过返回 undefined；可读取整个表单做跨字段校验。 */
  validator?: (value: unknown, form: Record<string, any>) => string | undefined
  /** 本字段变化时需要联动重新校验的其他字段（如课程权重三项互相联动）。 */
  relatedProps?: string[]
}

/** CrudTable 依赖的 api 契约，与 Task4 七资源 GET/POST/PUT/DELETE 端点一致。 */
export interface CrudApi<T, F> {
  list: (params: ListParams) => Promise<PageResult<T>>
  create: (dto: F) => Promise<unknown>
  update: (id: number, dto: F) => Promise<unknown>
  remove: (id: number) => Promise<unknown>
}
