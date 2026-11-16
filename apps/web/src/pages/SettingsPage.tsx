import { useTheme, type ThemeMode } from '../theme/ThemeProvider'

const options: { value: ThemeMode; label: string }[] = [
  { value: 'system', label: 'Según el sistema' },
  { value: 'light', label: 'Claro' },
  { value: 'dark', label: 'Oscuro' },
]

export function SettingsPage() {
  const { mode, setMode } = useTheme()

  return (
    <div className="space-y-6">
      <h1 className="text-3xl font-normal">Ajustes</h1>

      <fieldset className="rounded-xl bg-surface p-4">
        <legend className="px-1 text-base font-medium">Apariencia</legend>
        {options.map((o) => (
          <label key={o.value} className="flex min-h-12 cursor-pointer items-center gap-3 text-base">
            <input
              type="radio"
              name="theme"
              value={o.value}
              checked={mode === o.value}
              onChange={() => setMode(o.value)}
              className="h-5 w-5 accent-primary"
            />
            {o.label}
          </label>
        ))}
        <p className="mt-2 text-xs text-muted">
          La preferencia se guarda solo en este navegador. Se sincronizará con Android cuando exista el servidor
          (Sprint 8).
        </p>
      </fieldset>

      <section className="rounded-xl bg-surface p-4">
        <h2 className="text-base font-medium">Acerca de</h2>
        <p className="mt-1 text-sm">Versión 0.1.0-sprint1</p>
      </section>
    </div>
  )
}
