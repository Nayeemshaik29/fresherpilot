import { useQuery } from '@tanstack/react-query'
import { api, type Me, type ProfileView, type Providers } from './api'
import { useToken } from './auth'

export function useMe() {
  const token = useToken()
  return useQuery({
    queryKey: ['me', token],
    queryFn: () => api.get<Me>('/api/me'),
    enabled: Boolean(token),
    retry: false,
  })
}

export function useProviders() {
  return useQuery({ queryKey: ['providers'], queryFn: () => api.get<Providers>('/api/auth/providers'), retry: 1 })
}

export function useProfile(enabled = true) {
  return useQuery({
    queryKey: ['profile'],
    queryFn: () => api.get<ProfileView>('/api/profile'),
    enabled,
    retry: false,
  })
}
