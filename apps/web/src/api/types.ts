/**
 * Hand-written mirror of shared/api-contracts/openapi.yaml (components.schemas).
 * Future: generate these from the spec (e.g. openapi-typescript) once the backend exists.
 */

export type ThemeMode = 'system' | 'light' | 'dark'

export interface ApiError {
  code: string
  message: string
}

export interface HealthResponse {
  status: 'ok'
  apiVersion: string
}

export interface UserSettings {
  themeMode: ThemeMode
  version: number
  updatedAt: string
}
