import { ref } from 'vue'
import client from '../api/client'

export interface UserSession {
  userId: string
  admin: boolean
}

export const session = ref<UserSession>({
  userId: '',
  admin: false,
})

let loadingPromise: Promise<UserSession> | null = null

function readUserIdFromCookie(): string {
  const raw = document.cookie || ''
  for (const part of raw.split(';')) {
    const p = part.trim()
    if (!p.startsWith('userId=')) continue
    const v = p.slice('userId='.length)
    try {
      return decodeURIComponent(v)
    } catch {
      return v
    }
  }
  return ''
}

export async function loadSession(force = false): Promise<UserSession> {
  if (loadingPromise && !force) return loadingPromise
  loadingPromise = (async () => {
    const cookieUserId = readUserIdFromCookie()
    try {
      const { data } = await client.get<{ userId?: string; admin?: boolean }>('/auth/me')
      session.value = {
        userId: String(data?.userId ?? cookieUserId ?? ''),
        admin: !!data?.admin,
      }
    } catch {
      session.value = {
        userId: cookieUserId,
        admin: false,
      }
    }
    return session.value
  })()
  return loadingPromise
}
