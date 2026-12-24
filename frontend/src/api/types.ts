export type Role = 'SUPER_ADMIN' | 'CLINIC_ADMIN' | 'DOCTOR' | 'RECEPTIONIST'
export type Gender = 'MALE' | 'FEMALE' | 'OTHER'
export type VisitType = 'NEW' | 'FOLLOW_UP' | 'EMERGENCY'
export type Timing = 'AFTER_FOOD' | 'BEFORE_FOOD' | 'WITH_FOOD' | 'BEDTIME'

export interface UserInfo {
  id: string
  fullName: string
  role: Role
  clinicId: string | null
  doctorId: string | null
}

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  expiresInSeconds: number
  user: UserInfo
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface PatientSummary {
  id: string
  mrn: string
  fullName: string
  phone: string
  gender: Gender | null
  dateOfBirth: string | null
  lastVisitAt: string | null
}

export interface PatientProfile extends PatientSummary {
  bloodGroup: string | null
  abhaId: string | null
  allergies: string | null
  chronicNotes: string | null
  whatsappConsent: boolean
  firstVisitAt: string | null
}

export interface RegisterPatient {
  phone: string
  fullName: string
  gender: Gender | null
  dateOfBirth: string | null
  bloodGroup: string | null
  whatsappConsent: boolean
}

export interface Medicine {
  id: number
  brandName: string
  genericName: string | null
  form: string | null
  strength: string | null
  custom: boolean
}

export interface Disease {
  id: number
  icd10Code: string | null
  name: string
  category: string | null
}

export interface Vitals {
  bp: string | null
  pulse: number | null
  tempF: number | null
  weightKg: number | null
  spo2: number | null
}

export interface DiagnosisInput {
  diseaseId: number | null
  freeText: string | null
  primary: boolean
}

export interface ItemInput {
  medicineId: number | null
  medicineName: string | null
  dosage: string | null
  frequency: string
  timing: Timing | null
  durationDays: number
  quantity: number | null
  instructions: string | null
}

export interface VisitDetails {
  visitType: VisitType
  chiefComplaint: string | null
  symptoms: string | null
  vitals: Vitals | null
  clinicalNotes: string | null
  advice: string | null
  followUpDate: string | null
  diagnoses: DiagnosisInput[]
  prescription: { items: ItemInput[] } | null
}

export interface CreateVisit extends VisitDetails {
  patient: { id: string }
}

export interface VisitSaved {
  visitId: string
  patientId: string
  prescriptionId: string | null
  endDate: string | null
  reminderScheduledFor: string | null
  whatsappStatus: 'QUEUED' | 'SKIPPED' | null
}

export interface Diagnosis {
  diseaseId: number | null
  icd10Code: string | null
  name: string
  primary: boolean
}

export interface VisitSummary {
  id: string
  visitDate: string
  visitType: VisitType
  status: string
  doctorName: string
  chiefComplaint: string | null
  diagnoses: Diagnosis[]
}

export interface PrescriptionItem extends Omit<ItemInput, 'medicineName'> {
  medicineName: string
}

export interface Prescription {
  id: string
  startDate: string
  endDate: string
  status: string
  revised: boolean
  items: PrescriptionItem[]
}

export interface Visit {
  id: string
  patientId: string
  patientName: string
  doctorId: string
  doctorName: string
  visitType: VisitType
  visitDate: string
  chiefComplaint: string | null
  symptoms: string | null
  vitals: Vitals | null
  clinicalNotes: string | null
  advice: string | null
  followUpDate: string | null
  status: string
  diagnoses: Diagnosis[]
  prescription: Prescription | null
}

export interface NotificationResult {
  status: string
  errorCode: string | null
}

export type ReminderStatus = 'PENDING' | 'QUEUED' | 'SENT' | 'CONFIRMED' | 'RESCHEDULE_REQUESTED' | 'FAILED' | 'CANCELLED'

export interface Reminder {
  id: string
  patientId: string
  patientName: string
  patientPhone: string
  doctorId: string
  doctorName: string
  visitId: string
  dueDate: string
  scheduledAt: string
  status: ReminderStatus
  sentAt: string | null
  cancelReason: string | null
}

export interface Count {
  name: string
  count: number
}

export interface MonthlyReport {
  month: string
  totalVisits: number
  uniquePatients: number
  newPatients: number
  returningPatients: number
  followUpVisits: number
  averageVisitsPerDay: number
  busiestWeekday: string | null
  topDiagnoses: (Count & { sharePercent: number; previousMonthCount: number })[]
  topMedicines: Count[]
  ageBands: Count[]
  genders: Count[]
  followUps: { reminded: number; delivered: number; read: number; returned: number; returnedPercent: number }
  whatsapp: { sent: number; delivered: number; failed: number; skipped: number }
  consultationFees: number
}
