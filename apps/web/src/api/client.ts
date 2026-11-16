/**
 * Typed API abstraction for the FUTURE sync backend (Sprint 8).
 *
 * Status in Sprint 1: no backend exists. When VITE_API_BASE_URL is empty (the default)
 * every call fails fast with ApiNotConfiguredError and NO network request is made.
 * Types mirror shared/api-contracts/openapi.yaml.
 */
import type { ApiError, HealthResponse, UserSettings } from './types'

export class ApiNotConfiguredError extends Error {
  constructor() {
    super('API no configurada: el servidor de sincronización llega en el Sprint 8.')
    this.name = 'ApiNotConfiguredError'
  }
}

export class ApiRequestError extends Error {
  readonly status: number
  readonly body: ApiError | null

  constructor(status: number, body: ApiError | null) {
    super(body?.message ?? `HTTP ${status}`)
    this.name = 'ApiRequestError'
    this.status = status
    this.body = body
  }
}

export interface ApiClientOptions {
  baseUrl: string | undefined
  /** Injected for tests; defaults to global fetch. */
  fetchImpl?: typeof fetch
  /** Supplies the bearer token once authentication exists. Never logged. */
  getAccessToken?: () => string | null
}

export class ApiClient {
  private readonly baseUrl: string | null
  private readonly fetchImpl: typeof fetch
  private readonly getAccessToken: () => string | null

  constructor(options: ApiClientOptions) {
    const trimmed = options.baseUrl?.trim()
    this.baseUrl = trimmed ? trimmed.replace(/\/+$/, '') : null
    this.fetchImpl = options.fetchImpl ?? ((...args) => fetch(...args))
    this.getAccessToken = options.getAccessToken ?? (() => null)
  }

  get isConfigured(): boolean {
    return this.baseUrl !== null
  }

  private async request<T>(method: 'GET' | 'PUT' | 'POST', path: string, body?: unknown): Promise<T> {
    if (this.baseUrl === null) throw new ApiNotConfiguredError()
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    const token = this.getAccessToken()
    if (token) headers.Authorization = `Bearer ${token}`

    const res = await this.fetchImpl(`${this.baseUrl}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    if (!res.ok) {
      let parsed: ApiError | null = null
      try {
        parsed = (await res.json()) as ApiError
      } catch {
        parsed = null
      }
      throw new ApiRequestError(res.status, parsed)
    }
    return (await res.json()) as T
  }

  // Only endpoints already described in the OpenAPI contract. All are PLANNED server-side.
  health(): Promise<HealthResponse> {
    return this.request('GET', '/v1/health')
  }

  getSettings(): Promise<UserSettings> {
    return this.request('GET', '/v1/settings')
  }

  updateSettings(settings: UserSettings): Promise<UserSettings> {
    return this.request('PUT', '/v1/settings', settings)
  }
}

export const apiClient = new ApiClient({ baseUrl: import.meta.env.VITE_API_BASE_URL })
