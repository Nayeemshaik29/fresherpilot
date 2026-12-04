import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { RequireAuth } from './components/RequireAuth'
import { AuthCallbackPage } from './pages/AuthCallbackPage'
import { ConsentPage } from './pages/ConsentPage'
import { EmailPage } from './pages/EmailPage'
import { ExtensionConnectPage } from './pages/ExtensionConnectPage'
import { HomePage } from './pages/HomePage'
import { InboxPage } from './pages/InboxPage'
import { JobsPage } from './pages/JobsPage'
import { LearnPage } from './pages/LearnPage'
import { OnboardingPage } from './pages/OnboardingPage'
import { PrivacyPage } from './pages/PrivacyPage'
import { ProfilePage } from './pages/ProfilePage'
import { RoadmapPage } from './pages/RoadmapPage'
import { SignInPage } from './pages/SignInPage'
import { TrackerPage } from './pages/TrackerPage'

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 60_000, refetchOnWindowFocus: false } },
})

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<HomePage />} />
        <Route path="signin" element={<SignInPage />} />
        <Route path="auth/callback" element={<AuthCallbackPage />} />
        <Route path="consent" element={<RequireAuth><ConsentPage /></RequireAuth>} />
        <Route path="privacy" element={<PrivacyPage />} />
        <Route path="onboarding" element={<RequireAuth><OnboardingPage /></RequireAuth>} />
        <Route path="extension/connect" element={<RequireAuth><ExtensionConnectPage /></RequireAuth>} />
        <Route path="jobs" element={<JobsPage />} />
        <Route path="jobs/applications" element={<TrackerPage />} />
        <Route path="learn" element={<LearnPage />} />
        <Route path="learn/:id" element={<RoadmapPage />} />
        <Route path="inbox" element={<InboxPage />} />
        <Route path="inbox/:id" element={<RequireAuth><EmailPage /></RequireAuth>} />
        <Route path="profile" element={<ProfilePage />} />
        <Route path="*" element={<HomePage />} />
      </Route>
    </Routes>
  )
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AppRoutes />
      </BrowserRouter>
    </QueryClientProvider>
  )
}
