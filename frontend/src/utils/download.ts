import { api } from '@/api/http'
import type { TicketResponse } from '@/types'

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

