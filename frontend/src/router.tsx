import { createBrowserRouter, Navigate } from 'react-router'
import { AppLayout, Home, Only } from './components/AppLayout'
import { AccountPage } from './pages/AccountPage'
import { ClinicPage } from './pages/ClinicPage'
import { ClinicsPage } from './pages/ClinicsPage'
import { CorrectPatientPage } from './pages/CorrectPatientPage'
import { ForgotPasswordPage } from './pages/ForgotPasswordPage'
import { ChooseLoginPage, LoginPage } from './pages/LoginPage'
import { MessagesPage } from './pages/MessagesPage'
import { NewPatientPage } from './pages/NewPatientPage'
import { OverviewPage } from './pages/OverviewPage'
import { PatientPage } from './pages/PatientPage'
import { RemindersPage } from './pages/RemindersPage'
import { ReportPage } from './pages/ReportPage'
import { StaffPage } from './pages/StaffPage'
import { EditVisitPage, NewVisitPage } from './pages/VisitFormPage'
import { VisitPage } from './pages/VisitPage'

export const router = createBrowserRouter([
  { path: '/login', element: <ChooseLoginPage /> },
  { path: '/login/:role', element: <LoginPage /> },
  { path: '/forgot-password', element: <ForgotPasswordPage /> },
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/account', element: <AccountPage /> },
      { element: <Only roles={['SUPER_ADMIN']} />, children: [{ path: '/clinics', element: <ClinicsPage /> }] },
      {
        element: <Only roles={['CLINIC_ADMIN']} />,
        children: [
          { path: '/overview', element: <OverviewPage /> },
          { path: '/staff', element: <StaffPage /> },
          { path: '/messages', element: <MessagesPage /> },
          { path: '/clinic', element: <ClinicPage /> },
        ],
      },
      {
        element: <Only roles={['DOCTOR', 'RECEPTIONIST']} />,
        children: [
          { path: '/patients/new', element: <NewPatientPage /> },
          { path: '/patients/:patientId/correct', element: <CorrectPatientPage /> },
          { path: '/reminders', element: <RemindersPage /> },
        ],
      },
      {
        element: <Only roles={['DOCTOR']} />,
        children: [
          { path: '/patients/:patientId', element: <PatientPage /> },
          { path: '/patients/:patientId/visits/new', element: <NewVisitPage /> },
          { path: '/reports', element: <ReportPage /> },
          { path: '/visits/:visitId', element: <VisitPage /> },
          { path: '/visits/:visitId/edit', element: <EditVisitPage /> },
        ],
      },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
])
