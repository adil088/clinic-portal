import { createBrowserRouter, Navigate } from 'react-router'
import { AppLayout, DoctorOnly } from './components/AppLayout'
import { LoginPage } from './pages/LoginPage'
import { NewPatientPage } from './pages/NewPatientPage'
import { PatientPage } from './pages/PatientPage'
import { PatientSearchPage } from './pages/PatientSearchPage'
import { EditVisitPage, NewVisitPage } from './pages/VisitFormPage'
import { VisitPage } from './pages/VisitPage'

export const router = createBrowserRouter([
  { path: '/login', element: <LoginPage /> },
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <PatientSearchPage /> },
      { path: '/patients/new', element: <NewPatientPage /> },
      {
        element: <DoctorOnly />,
        children: [
          { path: '/patients/:patientId', element: <PatientPage /> },
          { path: '/patients/:patientId/visits/new', element: <NewVisitPage /> },
          { path: '/visits/:visitId', element: <VisitPage /> },
          { path: '/visits/:visitId/edit', element: <EditVisitPage /> },
        ],
      },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
])
