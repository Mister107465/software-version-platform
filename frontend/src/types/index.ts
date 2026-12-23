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

