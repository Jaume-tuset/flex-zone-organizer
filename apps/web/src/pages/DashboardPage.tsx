import { apiClient } from '../api/client'
import { StatusChip } from '../components/StatusChip'
import { useOnlineStatus } from '../hooks/useOnlineStatus'

/** Future modules. Shown as clearly labelled placeholders — nothing here is implemented. */
const plannedModules = [
  { title: 'Horario de trabajo', description: 'Horario diario e importación desde imágenes compartidas.', sprint: 2 },
  { title: 'Checklist de preparación', description: 'Pasos editables de preparación de furgoneta y almacén.', sprint: 2 },
  { title: 'Almacén y vehículo', description: 'Patios, posiciones y referencias configurables.', sprint: 3 },
  { title: 'Paquetes y bolsas', description: 'Identificación y organización de paquetes.', sprint: 4 },
  { title: 'Zonas geográficas', description: 'Agrupación de entregas por zonas.', sprint: 5 },
  { title: 'Ruta', description: 'Orden de entrega con motor de rutas real.', sprint: 6 },
  { title: 'Entregas', description: 'Progreso, fallidas y pendientes.', sprint: 7 },
]

export function DashboardPage() {
  const online = useOnlineStatus()
  const networkLabel = online ? 'En línea' : 'Sin conexión'

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-3xl font-normal">Panel del día</h1>
        <p className="mt-1 text-sm text-muted">
          Base técnica (Sprint 1). Los módulos operativos aún no están implementados.
        </p>
      </header>

      <section aria-labelledby="status-title" className="rounded-xl bg-surface p-4">
        <div className="mb-2 flex items-center justify-between gap-2">
          <h2 id="status-title" className="text-base font-medium">
            Estado
          </h2>
          <StatusChip indicator={online ? 'online' : 'offline'} label={networkLabel} />
        </div>
        <dl className="space-y-1 text-sm">
          <div>
            <dt className="inline text-muted">Red (según el navegador): </dt>
            <dd className="inline font-medium">{networkLabel}</dd>
          </div>
          <div>
            <dt className="inline text-muted">Sincronización: </dt>
            <dd className="inline font-medium">
              {apiClient.isConfigured ? 'Servidor configurado (sin sincronización implementada)' : 'No disponible'}
            </dd>
          </div>
        </dl>
        <p className="mt-2 text-xs text-muted">
          El servidor de sincronización llega en el Sprint 8. Esta versión web no guarda ni envía datos operativos.
        </p>
      </section>

      <section aria-labelledby="modules-title">
        <h2 id="modules-title" className="mb-3 text-base font-medium">
          Módulos
        </h2>
        <ul className="grid gap-3 sm:grid-cols-2">
          {plannedModules.map((m) => (
            <li key={m.title} className="rounded-xl border border-outline p-4">
              <div className="text-sm font-medium">{m.title}</div>
              <p className="mt-1 text-xs text-muted">{m.description}</p>
              <span className="mt-2 inline-block text-xs font-medium text-primary">
                Próximamente · Sprint {m.sprint}
              </span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
