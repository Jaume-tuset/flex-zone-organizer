export type StatusIndicator = 'online' | 'offline' | 'sync-pending' | 'sync-error'

const styles: Record<StatusIndicator, string> = {
  online: 'bg-success text-on-success',
  offline: 'bg-surface-variant text-muted',
  'sync-pending': 'bg-warning text-on-warning',
  'sync-error': 'bg-danger text-on-danger',
}

export function StatusChip({ indicator, label }: { indicator: StatusIndicator; label: string }) {
  return (
    <span
      role="status"
      data-indicator={indicator}
      className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-sm font-medium ${styles[indicator]}`}
    >
      <span aria-hidden="true" className="h-2 w-2 rounded-full bg-current" />
      {label}
    </span>
  )
}
