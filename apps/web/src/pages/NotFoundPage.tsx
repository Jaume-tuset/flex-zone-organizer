import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <div className="space-y-3">
      <h1 className="text-3xl font-normal">Página no encontrada</h1>
      <Link to="/" className="text-primary underline">
        Volver al inicio
      </Link>
    </div>
  )
}
