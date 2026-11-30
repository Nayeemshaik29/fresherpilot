import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { useToken } from '@/lib/auth'

export function RequireAuth({ children }: { children: ReactNode }) {
  const token = useToken()
  return token ? children : <Navigate to="/signin" replace />
}
