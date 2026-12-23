import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { clearTokens, getAccessToken, getRefreshToken, setTokens } from '@/utils/token'
import type { ApiResponse, AuthResponse } from '@/types'

const service = axios.create({
  baseURL: '/api/v1',
  timeout: 30000
})

service.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

let refreshing: Promise<string> | null = null

async function refreshAccessToken(): Promise<string> {
  if (!refreshing) {
    refreshing = (async () => {
      const refreshToken = getRefreshToken()
      if (!refreshToken) throw new Error('no refresh token')
      const { data } = await axios.post<ApiResponse<AuthResponse>>('/api/v1/auth/refresh', { refreshToken })
      if (data.code !== 0) throw new Error(data.message)
      setTokens(data.data.accessToken, data.data.refreshToken)
      return data.data.accessToken
    })().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

function redirectToLogin() {
  clearTokens()
  if (!window.location.pathname.startsWith('/login')) {
    const redirect = encodeURIComponent(window.location.pathname + window.location.search)
    window.location.href = `/login?redirect=${redirect}`
  }
}

service.interceptors.response.use(
  (response) => response.data,
  async (error) => {
    const { response, config } = error
    if (response && config && !config._retry && response.status === 401 &&
        !String(config.url || '').includes('/auth/')) {
      config._retry = true
      try {
        const token = await refreshAccessToken()
        config.headers = config.headers || {}
        config.headers.Authorization = `Bearer ${token}`
        return service.request(config)
      } catch {
        redirectToLogin()
        return Promise.reject(new Error('登录已过期，请重新登录'))
      }
    }
    const message = response?.data?.message || (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '网络异常，请稍后重试')
    if (!config?.silent && response?.status !== 401) {
      ElMessage.error(message)
    }
    if (response?.status === 401 && !String(config?.url || '').includes('/auth/')) {
      redirectToLogin()
    }
    return Promise.reject(Object.assign(new Error(message), { data: response?.data?.data, status: response?.status }))
  }
)

async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = (await service.request(config)) as unknown as ApiResponse<T>
  if (response.code !== 0) {
    throw new Error(response.message || '请求失败')
  }
  return response.data
}

export const api = {
  get<T>(url: string, config?: AxiosRequestConfig) {
    return request<T>({ ...config, method: 'GET', url })
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig) {
    return request<T>({ ...config, method: 'POST', url, data })
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig) {
    return request<T>({ ...config, method: 'PUT', url, data })
  },
  patch<T>(url: string, data?: unknown, config?: AxiosRequestConfig) {
    return request<T>({ ...config, method: 'PATCH', url, data })
  },
  delete<T>(url: string, config?: AxiosRequestConfig) {
    return request<T>({ ...config, method: 'DELETE', url })
  }
}

declare module 'axios' {
  export interface AxiosRequestConfig {
    silent?: boolean
    _retry?: boolean
  }
}

