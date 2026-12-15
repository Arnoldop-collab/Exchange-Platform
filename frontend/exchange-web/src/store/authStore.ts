import { create } from 'zustand'
import { exchangeApi } from '../api/exchange'
import { getToken, setToken } from '../api/client'

type AuthState = {
  token: string | null
  email: string | null
  loading: boolean
  hydrate: () => Promise<void>
  login: (email: string, password: string, totpCode?: string) => Promise<void>
  register: (email: string, password: string, displayName: string) => Promise<void>
  logout: () => void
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
      setToken(null)
      set({ token: null, email: null })
    }
  },
  async login(email, password, totpCode) {
    set({ loading: true })
    try {
      const data = await exchangeApi.login(email, password, totpCode)
      setToken(data.accessToken)
      set({ token: data.accessToken, email: data.user?.email ?? email })
    } finally {
      set({ loading: false })
    }
  },
  async register(email, password, displayName) {
    set({ loading: true })
    try {
      const data = await exchangeApi.register(email, password, displayName)
      setToken(data.accessToken)
      set({ token: data.accessToken, email: data.user?.email ?? email })
    } finally {
      set({ loading: false })
    }
  },
  logout() {
    setToken(null)
    set({ token: null, email: null })
  },
}))
