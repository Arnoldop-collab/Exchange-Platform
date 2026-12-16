import axios, { type AxiosError } from 'axios'
import type { ApiResponse } from './types'

const TOKEN_KEY = 'exchange_access_token'
const REFRESH_KEY = 'exchange_refresh_token'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string | null) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

export function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_KEY)
}

export function setRefreshToken(token: string | null) {
  if (token) localStorage.setItem(REFRESH_KEY, token)
  else localStorage.removeItem(REFRESH_KEY)
}

export const http = axios.create({
  baseURL: '/',
  timeout: 15000,
})

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

export async function apiGet<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const res = await http.get<ApiResponse<T>>(url, { params })
  assertOk(res.data)
  return res.data.data
}

export async function apiPost<T>(url: string, body?: unknown): Promise<T> {
  const res = await http.post<ApiResponse<T>>(url, body)
  assertOk(res.data)
  return res.data.data
}

export async function apiPut<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const res = await http.put<ApiResponse<T>>(url, null, { params })
  assertOk(res.data)
  return res.data.data
}

export async function apiDelete<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const res = await http.delete<ApiResponse<T>>(url, { params })
  assertOk(res.data)
  return res.data.data
}

function assertOk<T>(body: ApiResponse<T>) {
  if (body.code !== 'OK') {
    throw new Error(body.message || body.code)
  }
}

export function errorMessage(err: unknown): string {
  const ax = err as AxiosError<ApiResponse<unknown>>
  if (ax.response?.data?.message) return ax.response.data.message
  if (ax.message) return ax.message
  return String(err)
}

export function errorCode(err: unknown): string | null {
  const ax = err as AxiosError<ApiResponse<unknown>>
  return ax.response?.data?.code ?? null
}
