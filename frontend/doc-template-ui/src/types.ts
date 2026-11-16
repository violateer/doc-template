export type FileType = 'DOCX' | 'XLSX';
export type ExportType = 'ORIGINAL' | 'PDF';

export interface TemplateRow {
  id: number;
  template_code: string;
  template_name: string;
  file_type: FileType;
  export_type: ExportType;
  current_version_id: number | null;
  status: string;
  remark: string | null;
  create_time: string | null;
  update_time: string | null;
}

export interface VersionRow {
  id: number;
  template_id: number;
  version_no: number;
  file_name: string;
  file_url: string;
  file_sha256: string | null;
  create_time: string | null;
}

export interface DataBlockRow {
  id: number;
  template_id: number;
  block_code: string;
  block_name: string;
  data_source_type: 'JAVA' | 'SQL' | 'API';
  data_source_config: string;
  param_config: string;
  sort_order: number;
  status: string;
}

export interface RecordRow {
  id: number;
  template_id: number;
  template_version_id: number | null;
  template_name?: string | null;
  export_type: ExportType;
  request_params: string | null;
  result_file_url: string | null;
  result_file_name?: string | null;
  has_result_file?: boolean;
  status: 'SUCCESS' | 'FAILED' | 'NOT_IMPLEMENTED' | string;
  error_message: string | null;
  create_by: string | null;
  create_time: string | null;
}

export interface PlaceholderInfo {
  template_id: number;
  version_id: number | null;
  version_no?: number | null;
  file_type: FileType;
  file_name?: string;
  placeholders: string[];
  sample_params: Record<string, unknown>;
  /** 循环体内部的字段，由数组项提供，模拟生成时不需要手填 */
  loop_fields?: string[];
}

export interface ProviderItem {
  code: string;
  implementation: string;
}

/** 数据字典（主表）：一本字典一行，`item_count` 由后端 LEFT JOIN 算出 */
export interface DictRow {
  id: number;
  dict_code: string;
  dict_name: string;
  remark: string | null;
  item_count: number | null;
  create_time: string | null;
  update_time: string | null;
}

/** 字典项（子表）：一行 = 一个「值 → 显示名」映射 */
export interface DictItemRow {
  id: number;
  dict_id: number;
  item_value: string;
  item_label: string;
  sort_order: number;
}

export interface DataSourceItem {
  code: string;
  description: string;
  bean: boolean;
}

/** 后端分页接口的通用返回结构（例如生成记录列表）。 */
export interface PageResult<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
  pages: number;
}

/** AI 标注的可用状态（`GET /ai/status`）。默认关闭时不返回模型名。 */
export interface AiStatus {
  enabled: boolean;
  model: string | null;
  max_attempts: number;
  max_input_chars: number;
  /** 是否记录思维链；关掉时详情页不显示思考过程与回答原文 */
  trace_enabled?: boolean;
}

/** AI 导入任务（列表行）。上传即开始分析，这一行就是任务本身。 */
export interface AiImportRow {
  id: number;
  file_name: string;
  file_url: string;
  file_sha256: string | null;
  file_type: FileType;
  template_name: string;
  template_code: string;
  hint: string | null;
  status: 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELED' | string;
  stage: string | null;
  template_id: number | null;
  error_message: string | null;
  create_by: string | null;
  create_time: string | null;
  start_time: string | null;
  finish_time: string | null;
  elapsed_ms: number | null;
  has_file?: boolean;
  /** 重新分析：任何不在执行中的任务都能点，已生成模板的会写回原模板 */
  can_rerun?: boolean;
  can_delete?: boolean;
}

/** 一次尝试的记录：思考过程、回答原文与用量。提示词只落库，接口不返回。 */
export interface AiTraceRow {
  id: number;
  import_id: number;
  attempt: number;
  stage: string | null;
  model: string | null;
  reasoning: string | null;
  content: string | null;
  prompt_tokens: number | null;
  completion_tokens: number | null;
  elapsed_ms: number | null;
  error: string | null;
  create_time: string | null;
}

/** 任务详情：比列表多失败原因、思维链与阶段顺序。 */
export interface AiImportDetail extends AiImportRow {
  stages: string[];
  failures: { attempt: number; stage: string | null; error: string; elapsed_ms: number }[];
  traces: AiTraceRow[];
}

/**
 * 轮询用的轻量进度：形状与详情一致，但没有失败原因汇总，
 * 失败原因由前端按带 `error` 的思维链行现算。
 */
export interface AiImportProgress extends Omit<AiImportDetail, 'failures' | 'traces'> {
  traces: AiTraceRow[];
}

