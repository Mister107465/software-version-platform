import { api } from '@/api/http'
import type { TicketResponse } from '@/types'
import { getAccessToken } from '@/utils/token'

export async function requestTicket(fileType: 'VERSION_FILE' | 'DEP_FILE', fileId: number, instanceId?: number) {
  return api.post<TicketResponse>('/files/ticket', { fileType, fileId, instanceId })
}

export async function downloadByTicket(fileType: 'VERSION_FILE' | 'DEP_FILE', fileId: number, instanceId?: number) {
  const ticket = await requestTicket(fileType, fileId, instanceId)
  const a = document.createElement('a')
  a.href = ticket.url
  a.download = ticket.fileName
  a.rel = 'noopener'
  a.style.display = 'none'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  return ticket
}

export async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    return true
  } catch {
    const el = document.createElement('textarea')
    el.value = text
    el.style.position = 'fixed'
    el.style.opacity = '0'
    document.body.appendChild(el)
    el.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(el)
    return ok
  }
}

/**
 * 导出启动清单/脚本：接口需要登录，因此用 fetch 携带令牌并触发浏览器下载。
 */
export async function downloadLaunchExport(recordId: number, format: 'json' | 'sh') {
  const response = await fetch(`/api/v1/launch-records/${recordId}/export?format=${format}`, {
    headers: { Authorization: `Bearer ${getAccessToken()}` }
  })
  if (!response.ok) {
    let message = '导出失败'
    try {
      const body = await response.json()
      message = body.message || message
    } catch {
      // ignore
    }
    throw new Error(message)
  }
  const blob = await response.blob()
  const disposition = response.headers.get('Content-Disposition') || ''
  let fileName = `launch-export-${recordId}.${format}`
  const match = disposition.match(/filename\*=UTF-8''([^;]+)/i) || disposition.match(/filename="?([^";]+)"?/i)
  if (match) {
    try {
      fileName = decodeURIComponent(match[1])
    } catch {
      fileName = match[1]
    }
  }
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(() => URL.revokeObjectURL(url), 3000)
}

async function fetchBlobWithAuth(url: string): Promise<{ blob: Blob; fileName?: string }> {
  const response = await fetch(url, { headers: { Authorization: `Bearer ${getAccessToken()}` } })
  if (!response.ok) {
    let message = '下载失败'
    try {
      const body = await response.json()
      message = body.message || message
    } catch {
      // ignore
    }
    throw new Error(message)
  }
  const disposition = response.headers.get('Content-Disposition') || ''
  let fileName: string | undefined
  const match = disposition.match(/filename\*=UTF-8''([^;]+)/i) || disposition.match(/filename="?([^";]+)"?/i)
  if (match) {
    try {
      fileName = decodeURIComponent(match[1])
    } catch {
      fileName = match[1]
    }
  }
  return { blob: await response.blob(), fileName }
}

export async function downloadLogFile(logId: number, fallbackName: string) {
  const { blob, fileName } = await fetchBlobWithAuth(`/api/v1/logs/${logId}/download`)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName || fallbackName || `log-${logId}.log`
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(() => URL.revokeObjectURL(url), 3000)
}
