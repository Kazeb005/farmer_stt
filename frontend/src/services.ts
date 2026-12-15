import { api } from './api'
import type { Crop, Dashboard, ExpenseList, Field, Harvest, Livestock, Session } from './api'

export const register = async (payload: { username: string; email: string; password: string }) =>
  (await api.post<Session>('/auth/register', payload)).data

export const login = async (payload: { identifier: string; password: string }) =>
  (await api.post<Session>('/auth/login', payload)).data

export const getFields = async () => (await api.get<Field[]>('/fields')).data
export const getCrops = async () => (await api.get<Crop[]>('/crops')).data
export const getLivestock = async () => (await api.get<Livestock[]>('/livestock')).data
export const getDashboard = async () => (await api.get<Dashboard>('/dashboard')).data
export const getCropHarvest = async (cropId: number) =>
  (await api.get<Harvest | null>(`/crops/${cropId}/harvest`)).data
export const getCropExpenses = async (cropId: number) =>
  (await api.get<ExpenseList>(`/crops/${cropId}/expenses`)).data

export const saveField = async (id: number | undefined, payload: unknown) =>
  id ? api.put(`/fields/${id}`, payload) : api.post('/fields', payload)

export const saveCrop = async (id: number | undefined, fieldId: string, payload: unknown) =>
  id ? api.put(`/crops/${id}`, payload) : api.post(`/fields/${fieldId}/crops`, payload)

export const createHarvest = async (cropId: number, payload: unknown) =>
  api.post(`/crops/${cropId}/harvest`, payload)

export const createExpense = async (cropId: number, payload: unknown) =>
  api.post(`/crops/${cropId}/expenses`, payload)

export const saveLivestock = async (id: number | undefined, payload: unknown) =>
  id ? api.put(`/livestock/${id}`, payload) : api.post('/livestock', payload)

export const deleteField = async (id: number) => api.delete(`/fields/${id}`)
export const deleteCrop = async (id: number) => api.delete(`/crops/${id}`)
export const deleteLivestock = async (id: number) => api.delete(`/livestock/${id}`)