import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { lazy } from 'react'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { RequireAuth } from './components/RequireAuth'
import { AuthCallbackPage } from './pages/AuthCallbackPage'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { JobsPage } from './pages/JobsPage'

/** Not needed for the first screen. The service worker precaches these chunks, so they still work offline. */
const AdminPage = lazy(() => import('./pages/AdminPage').then((x) => ({ default: x.AdminPage })))
const AdminPaymentsPage = lazy(() => import('./pages/AdminPaymentsPage').then((x) => ({ default: x.AdminPaymentsPage })))
const InboxPage = lazy(() => import('./pages/InboxPage').then((x) => ({ default: x.InboxPage })))
const LearnPage = lazy(() => import('./pages/LearnPage').then((x) => ({ default: x.LearnPage })))
const PrivacyPage = lazy(() => import('./pages/PrivacyPage').then((x) => ({ default: x.PrivacyPage })))
const ProfilePage = lazy(() => import('./pages/ProfilePage').then((x) => ({ default: x.ProfilePage })))
const SignInPage = lazy(() => import('./pages/SignInPage').then((x) => ({ default: x.SignInPage })))
const CompaniesPage = lazy(() => import('./pages/CompaniesPage').then((x) => ({ default: x.CompaniesPage })))
const CompanyPage = lazy(() => import('./pages/CompanyPage').then((x) => ({ default: x.CompanyPage })))
const ConsentPage = lazy(() => import('./pages/ConsentPage').then((x) => ({ default: x.ConsentPage })))
const EmailPage = lazy(() => import('./pages/EmailPage').then((x) => ({ default: x.EmailPage })))
const ExtensionConnectPage = lazy(() => import('./pages/ExtensionConnectPage').then((x) => ({ default: x.ExtensionConnectPage })))
const InterviewPage = lazy(() => import('./pages/InterviewPage').then((x) => ({ default: x.InterviewPage })))
const InterviewsPage = lazy(() => import('./pages/InterviewsPage').then((x) => ({ default: x.InterviewsPage })))
const InfoPage = (name: 'AboutPage' | 'ContactPage' | 'TermsPage' | 'RefundsPage' | 'ScamsPage') => lazy(() => import('./pages/InfoPages').then((x) => ({ default: x[name] })))
const AboutPage = InfoPage('AboutPage')
const ContactPage = InfoPage('ContactPage')
const TermsPage = InfoPage('TermsPage')
const RefundsPage = InfoPage('RefundsPage')
const ScamsPage = InfoPage('ScamsPage')
const PricingPage = lazy(() => import('./pages/PricingPage').then((x) => ({ default: x.PricingPage })))
const OnboardingPage = lazy(() => import('./pages/OnboardingPage').then((x) => ({ default: x.OnboardingPage })))
const RoadmapPage = lazy(() => import('./pages/RoadmapPage').then((x) => ({ default: x.RoadmapPage })))
const TrackerPage = lazy(() => import('./pages/TrackerPage').then((x) => ({ default: x.TrackerPage })))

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
        <Route path="pricing" element={<PricingPage />} />
        <Route path="about" element={<AboutPage />} />
        <Route path="contact" element={<ContactPage />} />
        <Route path="terms" element={<TermsPage />} />
        <Route path="refunds" element={<RefundsPage />} />
        <Route path="scams" element={<ScamsPage />} />
        <Route path="onboarding" element={<RequireAuth><OnboardingPage /></RequireAuth>} />
        <Route path="extension/connect" element={<RequireAuth><ExtensionConnectPage /></RequireAuth>} />
        <Route path="jobs" element={<JobsPage />} />
        <Route path="jobs/companies" element={<RequireAuth><CompaniesPage /></RequireAuth>} />
        <Route path="jobs/companies/:id" element={<RequireAuth><CompanyPage /></RequireAuth>} />
        <Route path="jobs/applications" element={<TrackerPage />} />
        <Route path="learn" element={<LearnPage />} />
        <Route path="learn/interview" element={<RequireAuth><InterviewsPage /></RequireAuth>} />
        <Route path="learn/interview/:id" element={<RequireAuth><InterviewPage /></RequireAuth>} />
        <Route path="learn/:id" element={<RoadmapPage />} />
        <Route path="inbox" element={<InboxPage />} />
        <Route path="inbox/:id" element={<RequireAuth><EmailPage /></RequireAuth>} />
        <Route path="profile" element={<ProfilePage />} />
        <Route path="admin" element={<RequireAuth><AdminPage /></RequireAuth>} />
        <Route path="admin/payments" element={<RequireAuth><AdminPaymentsPage /></RequireAuth>} />
        <Route path="*" element={<NotFoundPage />} />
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
