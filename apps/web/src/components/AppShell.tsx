import { NavLink, Outlet } from 'react-router'

const links = [
  { to: '/', label: 'Inicio', end: true },
  { to: '/ajustes', label: 'Ajustes', end: false },
]

/** Desktop layout: fixed sidebar + content. Collapses to a top bar on narrow screens. */
export function AppShell() {
  return (
    <div className="flex min-h-screen flex-col md:flex-row">
      <aside className="border-b border-outline bg-surface md:w-60 md:shrink-0 md:border-r md:border-b-0">
        <div className="flex items-center gap-2 px-4 py-4">
          <img src="/favicon.svg" alt="" className="h-8 w-8" />
          <div>
            <div className="text-sm font-semibold leading-tight">Flex Zone Organizer</div>
            <div className="text-xs text-muted">Escritorio · Sprint 1</div>
          </div>
        </div>
        <nav aria-label="Principal" className="flex gap-1 px-2 pb-2 md:flex-col">
          {links.map((l) => (
            <NavLink
              key={l.to}
              to={l.to}
              end={l.end}
              className={({ isActive }) =>
                `rounded-full px-4 py-2 text-sm font-medium transition-colors ${
                  isActive ? 'bg-primary-container text-fg' : 'text-muted hover:bg-surface-variant'
                }`
              }
            >
              {l.label}
            </NavLink>
          ))}
        </nav>
      </aside>
      <main className="flex-1 px-4 py-6 md:px-8">
        <div className="mx-auto max-w-4xl">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
