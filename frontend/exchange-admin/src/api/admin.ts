import { apiGet, apiPost, apiPut } from './client'

export type AuthData = {
  accessToken: string
  user?: { email?: string; roles?: string[]; mfaEnabled?: boolean }
}

export const adminApi = {
  login(email: string, password: string, totpCode?: string) {
    return apiPost<AuthData>('/api/v1/auth/login', {
      email,
      password,
      ...(totpCode ? { totpCode } : {}),
    })
  },
  me() {
    return apiGet<{ email: string; roles?: string[]; mfaEnabled?: boolean }>('/api/v1/auth/me')
  },
  auditLogs(limit = 100, action?: string) {
    return apiGet<Array<Record<string, unknown>>>('/api/v1/admin/audit-logs', {
      limit,
      ...(action ? { action } : {}),
    })
  },
  users(limit = 50) {
    return apiGet<Array<Record<string, unknown>>>('/api/v1/admin/users', { limit })
  },
  orders(limit = 50, symbol?: string, status?: string) {
    return apiGet<Array<Record<string, unknown>>>('/api/v1/admin/orders', {
      limit,
      ...(symbol ? { symbol } : {}),
      ...(status ? { status } : {}),
    })
  },
  setUserStatus(userId: string, status: 'ACTIVE' | 'DISABLED') {
    return apiPut(`/api/v1/admin/users/${userId}/status`, { status })
  },
  runReconciliation() {
    return apiPost<{ balanced?: boolean }>('/api/v1/admin/reconciliation/run')
  },
}
