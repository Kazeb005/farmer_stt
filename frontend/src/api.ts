import axios, { AxiosError } from 'axios'

const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api'

export const api = axios.create({
  baseURL: API_URL,
  headers: { 'Content-Type': 'application/json' },
})

/** Carries the HTTP status so callers can react to it (e.g. sign out on 401) without parsing text. */
export class ApiError extends Error {
  constructor(message: string, readonly status?: number) {
    super(message)
  }
}

api.interceptors.response.use(
  response => response,
  (issue: AxiosError<{ message?: unknown; detail?: unknown; error?: unknown }>) => {
    const body = issue.response?.data
    const rawMessage = body?.message ?? body?.detail ?? body?.error
    const message = typeof rawMessage === 'string'
      ? rawMessage
      : Array.isArray(rawMessage)
        ? rawMessage.map(String).join(', ')
        : issue.response
          ? `Request failed (${issue.response.status})`
          : issue.message || 'The server could not be reached'
    return Promise.reject(new ApiError(message, issue.response?.status))
  },
)

export type CropStatus = 'PLANTED' | 'GROWING' | 'HARVESTED'
export type YieldUnit = 'KG' | 'TONS' | 'BAGS'
export type ExpenseCategory = 'SEEDS' | 'FERTILIZER' | 'LABOR' | 'EQUIPMENT'

export interface Field {
  id: number
  name: string
  location: string | null
  sizeHectares: number
  soilType: string | null
}

export interface Crop {
  id: number
  name: string
  type: string | null
  plantingDate: string | null
  expectedHarvestDate: string | null
  status: CropStatus
  fieldId: number
}

export interface Harvest {
  id: number
  harvestDate: string
  yieldQuantity: number
  unit: YieldUnit
}

export interface Expense {
  id: number
  category: ExpenseCategory
  amount: number
  expenseDate: string
}

export interface ExpenseList {
  items: Expense[]
  total: number
}

export interface Livestock {
  id: number
  type: string
  count: number
  healthStatus: string | null
  acquisitionDate: string | null
  fieldId: number
}

export interface CropSummary {
  cropId: number
  cropName: string
  fieldName: string
  status: CropStatus
  totalExpenses: number
  totalYield: number | null
  yieldUnit: YieldUnit | null
}

export interface Dashboard {
  fieldCount: number
  activeCropCount: number
  harvestedCropCount: number
  totalExpenses: number
  crops: CropSummary[]
  noData: boolean
}

export interface Session {
  token: string
  username: string
  email: string
}

export function setToken(value: string | null) {
  if (value) localStorage.setItem('farm-token', value)
  else localStorage.removeItem('farm-token')
  if (value) api.defaults.headers.common.Authorization = `Bearer ${value}`
  else delete api.defaults.headers.common.Authorization
}

const storedToken = localStorage.getItem('farm-token')
if (storedToken) api.defaults.headers.common.Authorization = `Bearer ${storedToken}`