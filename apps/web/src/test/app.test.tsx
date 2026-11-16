import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { ApiClient, ApiNotConfiguredError, ApiRequestError } from '../api/client'
import { THEME_STORAGE_KEY, ThemeProvider, parseThemeMode, resolveIsDark } from '../theme/ThemeProvider'

function renderApp(path = '/') {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </ThemeProvider>,
  )
}

describe('app shell', () => {
  it('starts on the dashboard with status and labelled placeholders', () => {
    renderApp()
    expect(screen.getByRole('heading', { name: 'Panel del día' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(/En línea|Sin conexión/)
    expect(screen.getAllByText(/Próximamente · Sprint/)).toHaveLength(7)
  })

  it('navigates between dashboard and settings', async () => {
    const user = userEvent.setup()
    renderApp()
    await user.click(screen.getByRole('link', { name: 'Ajustes' }))
    expect(screen.getByRole('heading', { name: 'Ajustes' })).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Inicio' }))
    expect(screen.getByRole('heading', { name: 'Panel del día' })).toBeInTheDocument()
  })

  it('shows a not-found page for unknown routes', () => {
    renderApp('/no-existe')
    expect(screen.getByRole('heading', { name: 'Página no encontrada' })).toBeInTheDocument()
  })
})

describe('theme', () => {
  it('applies dark mode and persists the choice', async () => {
    const user = userEvent.setup()
    renderApp('/ajustes')
    await user.click(screen.getByLabelText('Oscuro'))
    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark')

    await user.click(screen.getByLabelText('Claro'))
    expect(document.documentElement).not.toHaveClass('dark')
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light')
  })

  it('restores the stored preference on startup', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark')
    renderApp('/ajustes')
    expect(screen.getByLabelText('Oscuro')).toBeChecked()
    expect(document.documentElement).toHaveClass('dark')
  })

  it('parses and resolves modes like Android', () => {
    expect(parseThemeMode(null)).toBe('system')
    expect(parseThemeMode('purple')).toBe('system')
    expect(resolveIsDark('system', true)).toBe(true)
    expect(resolveIsDark('light', true)).toBe(false)
    expect(resolveIsDark('dark', false)).toBe(true)
  })
})

describe('api client', () => {
  it('makes no request when the API is not configured', async () => {
    const fetchImpl = vi.fn()
    const client = new ApiClient({ baseUrl: '', fetchImpl })
    expect(client.isConfigured).toBe(false)
    await expect(client.health()).rejects.toBeInstanceOf(ApiNotConfiguredError)
    expect(fetchImpl).not.toHaveBeenCalled()
  })

  it('sends typed requests with auth header when configured', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ themeMode: 'dark', version: 2, updatedAt: '2026-11-16T00:00:00Z' }), {
        status: 200,
      }),
    )
    const client = new ApiClient({ baseUrl: 'https://api.example.test/', fetchImpl, getAccessToken: () => 't0k' })
    const s = await client.getSettings()
    expect(s.themeMode).toBe('dark')
    const [url, init] = fetchImpl.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('https://api.example.test/v1/settings')
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer t0k')
  })

  it('surfaces server errors as ApiRequestError', async () => {
    const fetchImpl = vi
      .fn()
      .mockResolvedValue(new Response(JSON.stringify({ code: 'CONFLICT', message: 'Versión obsoleta' }), { status: 409 }))
    const client = new ApiClient({ baseUrl: 'https://api.example.test', fetchImpl })
    await expect(client.getSettings()).rejects.toMatchObject({ status: 409, body: { code: 'CONFLICT' } })
    await expect(client.getSettings()).rejects.toBeInstanceOf(ApiRequestError)
  })
})
