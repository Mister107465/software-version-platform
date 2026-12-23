import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { api } from '@/api/http'
import type { AuthResponse, UserVO } from '@/types'
import { clearTokens, getAccessToken, getStoredUser, setStoredUser, setTokens } from '@/utils/token'

const ADMIN_ENTRY_PERMISSIONS = [
  'dashboard:view', 'version:write', 'version:review', 'version:publish', 'dep:write', 'dep:publish',
  'user:manage', 'role:manage', 'source:manage', 'audit:read'
]

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref(getAccessToken())
  const user = ref<UserVO | null>(getStoredUser<UserVO>())

  const isLoggedIn = computed(() => !!accessToken.value)
  const permissions = computed(() => user.value?.permissions || [])
  const roles = computed(() => user.value?.roles || [])
  const canAccessAdmin = computed(() => permissions.value.some((p) => ADMIN_ENTRY_PERMISSIONS.includes(p)))

  function applyAuth(data: AuthResponse) {
    accessToken.value = data.accessToken
    user.value = data.user
    setTokens(data.accessToken, data.refreshToken)
    setStoredUser(data.user)
  }

  async function login(username: string, password: string) {
    const data = await api.post<AuthResponse>('/auth/login', { username, password })
    applyAuth(data)
    return data
  }

  async function register(payload: { username: string; password: string; nickname?: string; email?: string }) {
    return api.post<UserVO>('/auth/register', payload)
  }

  async function fetchMe() {
    if (!accessToken.value) return null
    const data = await api.get<UserVO>('/auth/me')
    user.value = data
    setStoredUser(data)
    return data
  }

  function setUser(data: UserVO) {
    user.value = data
    setStoredUser(data)
  }

  async function logout() {
    try {
      const refreshToken = localStorage.getItem('vp_refresh_token')
      if (refreshToken) {
        await api.post('/auth/logout', { refreshToken }, { silent: true })
      }
    } catch {
      // 退出时忽略网络异常
    }
    clearTokens()
    accessToken.value = ''
    user.value = null
  }

  function has(permission: string) {
    return permissions.value.includes(permission)
  }

  function hasAny(list: string[]) {
    return list.some((p) => has(p))
  }

  return {
    accessToken, user, isLoggedIn, permissions, roles, canAccessAdmin,
    login, register, fetchMe, setUser, logout, has, hasAny
  }
})

