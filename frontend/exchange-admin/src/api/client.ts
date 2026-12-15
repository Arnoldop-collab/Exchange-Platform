import axios, { type AxiosError } from 'axios'

const TOKEN_KEY = 'exchange_admin_token'

export type ApiResponse<T> = {
  code: string
  message: string
  traceId: string
  data: T
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string | null) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

export const http = axios.create({
  baseURL: '/',
  timeout: 20000,
})

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

export async function apiGet<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const res = await http.get<ApiResponse<T>>(url, { params })
  if (res.data.code !== 'OK') throw new Error(res.data.message || res.data.code)
  return res.data.data
}

export async function apiPost<T>(url: string, body?: unknown): Promise<T> {
  const res = await http.post<ApiResponse<T>>(url, body)
  if (res.data.code !== 'OK') throw new Error(res.data.message || res.data.code)
  return res.data.data
}

export async function apiPut<T>(url: string, body?: unknown): Promise<T> {
  const res = await http.put<ApiResponse<T>>(url, body)
  if (res.data.code !== 'OK') throw new Error(res.data.message || res.data.code)
  return res.data.data
}

export function errorMessage(err: unknown): string {
  const ax = err as AxiosError<ApiResponse<unknown>>
  if (ax.response?.data?.message) return ax.response.data.message
  if (ax.message) return ax.message
  return String(err)
}
