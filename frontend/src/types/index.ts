export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface PageResult<T> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
}

export interface UserVO {
  id: number
  username: string
  nickname: string
  email?: string
  avatar?: string
  status: string
  roles: string[]
  permissions: string[]
  lastLoginAt?: string
  createdAt?: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: UserVO
}

export interface RoleVO {
  id: number
  code: string
  name: string
  description?: string
  builtIn: number
  permissionIds: number[]
  permissionCodes: string[]
}

export interface PermissionItem {
  id: number
  code: string
  name: string
  type: string
  sort: number
}

export interface OperationLog {
  id: number
  operatorId?: number
  operatorName?: string
  module: string
  action: string
  targetType?: string
  targetId?: string
  detailJson?: string
  ip?: string
  userAgent?: string
  result: string
  createdAt: string
}

export const ROLE_LABELS: Record<string, string> = {
  ADMIN: '超级管理员',
  PUBLISHER: '发布者',
  REVIEWER: '审核员',
  USER: '普通用户'
}

export interface SoftwareVO {
  id: number
  code: string
  name: string
  summary?: string
  description?: string
  iconUrl?: string
  category: string
  status: string
  createdBy?: number
  createdAt?: string
  updatedAt?: string
  versionCount: number
  latestVersion?: string
}

export interface SoftwareVersion {
  id: number
  softwareId: number
  versionNo: string
  channel: string
  status: string
  releaseNotes?: string
  releaseDate?: string
  publishedAt?: string
  publishedBy?: number
  createdBy?: number
  updatedBy?: number
  createdAt?: string
  updatedAt?: string
  lockVersion?: number
}

export interface VersionFile {
  id: number
  versionId: number
  fileName: string
  storageKey?: string
  size: number
  sha256: string
  sha1: string
  md5: string
  contentType?: string
  isPrimary: number
  createdAt?: string
}

export interface VersionReview {
  id: number
  versionId: number
  reviewerId: number
  result: string
  comment?: string
  createdAt: string
}

export interface DependencyView {
  id?: number
  targetPackageId: number
  namespace: string
  packageName: string
  displayName?: string
  targetVersionId?: number | null
  targetVersion?: string | null
  versionRange?: string | null
  required: boolean
}

export interface RelationRow {
  targetPackageId: number | undefined
  targetVersionId?: number | null
  versionRange?: string | null
  required: boolean
  packageLabel?: string
  targetVersionLabel?: string
}

export interface VersionDetail {
  version: SoftwareVersion
  software: SoftwareVO
  files: VersionFile[]
  dependencies: DependencyView[]
  reviews: VersionReview[]
  downloadCount: number
}

export interface DepPackage {
  id: number
  namespace: string
  name: string
  displayName?: string
  category: string
  description?: string
  homepage?: string
  license?: string
  status: string
  createdBy?: number
  createdAt?: string
  updatedAt?: string
}

export interface DepVersion {
  id: number
  packageId: number
  version: string
  status: string
  releaseNotes?: string
  publishedAt?: string
  createdBy?: number
  createdAt?: string
  updatedAt?: string
}

export interface DepFile {
  id: number
  depVersionId: number
  fileName: string
  storageKey?: string
  size: number
  sha256: string
  sha1: string
  md5: string
  contentType?: string
  createdAt?: string
}

export interface DepPackageDetail {
  pkg: DepPackage
  versions: DepVersion[]
}

export interface DepVersionDetail {
  version: DepVersion
  pkg: DepPackage
  files: DepFile[]
  dependencies: DependencyView[]
  downloadCount: number
}

export interface TicketResponse {
  url: string
  fileType: string
  fileId: number
  fileName: string
  size: number
  sha256: string
  sha1: string
  md5: string
  expiresAt: number
  expireSeconds: number
  sourceName: string
  sources: { name: string; type: string; baseUrl?: string; priority: number }[]
}

export interface DistSource {
  id: number
  name: string
  type: string
  baseUrl?: string
  bucket?: string
  priority: number
  status: string
  lastHealthAt?: string
  lastHealthOk?: number | null
  createdAt?: string
  updatedAt?: string
}

export interface ResolutionIssue {
  code: string
  level: 'ERROR' | 'WARN' | 'INFO'
  message: string
  packageCoordinate?: string
}

export interface ResolvedDependency {
  packageId: number
  namespace: string
  packageName: string
  displayName?: string
  versionId: number
  version: string
  fileId?: number | null
  fileName?: string | null
  fileSize?: number | null
  sha256?: string | null
  manual: boolean
  direct: boolean
}

export interface OptionalSuggestion {
  packageId: number
  namespace: string
  packageName: string
  displayName?: string
  versionId: number
  version: string
  versionRange?: string
  requiredBy: string
}

export interface ConstraintTrace {
  packageCoordinate: string
  constraints: string[]
}

export interface ResolutionResult {
  success: boolean
  versionId: number
  resolved: ResolvedDependency[]
  suggestions: OptionalSuggestion[]
  issues: ResolutionIssue[]
  constraintTrace: ConstraintTrace[]
}

export interface InstanceVO {
  id: number
  ownerId: number
  name: string
  softwareId: number
  softwareName?: string
  softwareCode?: string
  versionId: number
  versionNo?: string
  versionChannel?: string
  versionStatus?: string
  description?: string
  visibility: string
  status: string
  lockStatus: string
  lockHash?: string
  lockUpdatedAt?: string
  createdAt: string
  updatedAt: string
  resolution?: ResolutionResult | null
}

export interface ConfigItem {
  key: string
  label: string
  type: 'NUMBER' | 'STRING' | 'BOOLEAN' | 'ENUM'
  value: string
  defaultValue: string
  overridden: boolean
  options?: string[] | null
  min?: number | null
  max?: number | null
  description?: string
}

export interface LaunchPrecheckItem {
  code: string
  level: 'PASS' | 'WARN' | 'ERROR'
  title: string
  detail: string
}

export interface LaunchPrecheckReport {
  status: 'PASS' | 'WARN' | 'FAIL'
  passed: boolean
  items: LaunchPrecheckItem[]
  generatedAt: string
}

export interface LaunchRecordVO {
  id: number
  instanceId: number
  userId: number
  manifestHash: string
  precheckStatus: string
  precheck?: LaunchPrecheckReport | null
  commandText?: string | null
  manifest?: any
  createdAt: string
}

export interface LogIssueVO {
  id?: number
  lineNo: number
  severity: 'ERROR' | 'WARN' | 'INFO'
  ruleCode: string
  title: string
  detail: string
  suggestion?: string
}

export interface LogFileVO {
  id: number
  instanceId: number
  userId?: number
  logType: 'PRECHECK' | 'USER_UPLOAD' | 'DOWNLOAD' | 'PLATFORM' | string
  fileName: string
  size: number
  parseStatus: 'PENDING' | 'DONE' | 'FAILED' | string
  parseMessage?: string
  createdAt: string
  issueCount: number
  errorCount: number
  warnCount: number
}

export interface LogDetailVO {
  file: LogFileVO
  issues: LogIssueVO[]
  preview?: string | null
}

export interface DashboardTrendPoint {
  date: string
  count: number
}

export interface DashboardTopDownload {
  fileType: string
  fileId: number
  fileName: string
  count: number
}

export interface DashboardStats {
  softwareCount: number
  releasedVersionCount: number
  depPackageCount: number
  releasedDepVersionCount: number
  userCount: number
  instanceCount: number
  downloadCount: number
  logCount: number
  downloadsTrend: DashboardTrendPoint[]
  topDownloads: DashboardTopDownload[]
}

export const CHANNEL_LABELS: Record<string, string> = {
  STABLE: '稳定版',
  BETA: '测试版',
  ALPHA: '预览版'
}

export const VERSION_STATUS_LABELS: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '待审核',
  APPROVED: '待发布',
  RELEASED: '已发布',
  DEPRECATED: '已弃用',
  YANKED: '已召回'
}

export const DEP_CATEGORY_LABELS: Record<string, string> = {
  LIB: '基础库',
  PLUGIN: '插件',
  RUNTIME: '运行时',
  ASSET: '资源包'
}

export const SOFTWARE_CATEGORY_LABELS: Record<string, string> = {
  GAME_CLIENT: '游戏客户端',
  DESKTOP_APP: '桌面应用',
  TOOL: '工具软件',
  OTHER: '其他软件'
}
