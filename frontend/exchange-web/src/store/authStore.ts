import { create } from 'zustand'
import { exchangeApi } from '../api/exchange'
import { getRefreshToken, getToken, setRefreshToken, setToken } from '../api/client'

type AuthState = {
  token: string | null
  email: string | null
  loading: boolean
  hydrate: () => Promise<void>
  login: (email: string, password: string, totpCode?: string) => Promise<void>
  register: (email: string, password: string, displayName: string) => Promise<void>
  logout: () => Promise<void>
}

function persistSession(accessToken: string, refreshToken?: string | null) {
  setToken(accessToken)
  if (refreshToken) setRefreshToken(refreshToken)
}

export const useAuthStore = create<AuthState>((set) => ({
  token: getToken(),
  email: null,
  loading: false,
  async hydrate() {
    const token = getToken()
    if (!token) {
      set({ token: null, email: null })
      return
    }
    try {
      const me = await exchangeApi.me()
      set({ token, email: me.email })
    } catch {
      const refresh = getRefreshToken()
      if (refresh) {
        try {
          const data = await exchangeApi.refresh(refresh)
          persistSession(data.accessToken, data.refreshToken)
          set({ token: data.accessToken, email: data.user?.email ?? null })
          return
        } catch {
          /* fall through */
        }
      }
      setToken(null)
      setRefreshToken(null)
      set({ token: null, email: null })
    }
  },
  async login(email, password, totpCode) {
    set({ loading: true })
    try {
      const data = await exchangeApi.login(email, password, totpCode)
      persistSession(data.accessToken, data.refreshToken)
      set({ token: data.accessToken, email: data.user?.email ?? email })
    } finally {
      set({ loading: false })
    }
  },
  async register(email, password, displayName) {
    set({ loading: true })
    try {
      const data = await exchangeApi.register(email, password, displayName)
      persistSession(data.accessToken, data.refreshToken)
      set({ token: data.accessToken, email: data.user?.email ?? email })
    } finally {
      set({ loading: false })
    }
  },
  async logout() {
    const refresh = getRefreshToken()
    try {
      await exchangeApi.logout(refresh)
    } catch {
      /* local clear still */
    }
    setToken(null)
    setRefreshToken(null)
    set({ token: null, email: null })
  },
}))
