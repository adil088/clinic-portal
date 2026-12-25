export type Role = 'SUPER_ADMIN' | 'CLINIC_ADMIN' | 'DOCTOR' | 'RECEPTIONIST'
export type Gender = 'MALE' | 'FEMALE' | 'OTHER'
export type VisitType = 'NEW' | 'FOLLOW_UP' | 'EMERGENCY'
/** How a clinic sends messages to its patients. */
export type PatientChannel = 'EMAIL' | 'WHATSAPP'
export type Timing = 'AFTER_FOOD' | 'BEFORE_FOOD' | 'WITH_FOOD' | 'BEDTIME'

export interface UserInfo {
  id: string
  fullName: string
  role: Role
  clinicId: string | null
  doctorId: string | null
  patientChannel: PatientChannel | null // null for super admins
}

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  expiresInSeconds: number
  user: UserInfo
}

/** What an admin gets for the right password; setup is there until the authenticator app has been set up. */
export interface TwoStepChallenge {
  challenge: string
  setup: { secret: string; appLink: string } | null
}

export interface TwoStepResult {
  session: TokenResponse
  recoveryCodes: string[] // only right after the setup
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
  email: string | null
  gender: Gender | null
  dateOfBirth: string | null
  lastVisitAt: string | null
}

export interface PatientProfile extends PatientSummary {
  bloodGroup: string | null
  abhaId: string | null
  allergies: string | null
  chronicNotes: string | null
  messageConsent: boolean // for the channel the clinic uses now
  firstVisitAt: string | null
}

/** What reception may see and correct. */
export interface PatientDetails {
  phone: string
  fullName: string
  gender: Gender | null
  dateOfBirth: string | null
  email: string | null
}

export interface RegisterPatient extends PatientDetails {
  bloodGroup: string | null
  messageConsent: boolean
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
  requestId?: string
}

export interface VisitSaved {
  visitId: string
  patientId: string
  prescriptionId: string | null
  endDate: string | null
  reminderScheduledFor: string | null
  messageStatus: 'QUEUED' | 'SKIPPED' | null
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
  messages: { sent: number; delivered: number; failed: number; skipped: number }
  consultationFees: number
}

export type Plan = 'TRIAL' | 'BASIC' | 'PREMIUM'

export interface ClinicDetails {
  name: string
  type: 'CLINIC' | 'HOSPITAL'
  registrationNo: string | null
  phone: string | null
  email: string | null
  addressLine: string | null
  city: string | null
  state: string | null
  pincode: string | null
  timezone: string | null
}

export interface Clinic extends ClinicDetails {
  id: string
  status: 'ACTIVE' | 'SUSPENDED'
  createdAt: string
}

export interface ClinicSettings {
  reminderDaysBefore: number
  reminderSendHour: number
  quietHoursStart: number
  quietHoursEnd: number
  skipPastReminders: boolean
  messagesEnabled: boolean
  patientChannel: PatientChannel
  smsFallbackEnabled: boolean
  includeDiagnosis: boolean
  defaultLanguage: string
}

export interface StaffMember {
  id: string
  fullName: string
  email: string
  phone: string | null
  role: Role
  status: 'ACTIVE' | 'DISABLED'
  lastLoginAt: string | null
}

export interface DoctorDetails {
  registrationNo: string
  specialization: string | null
  qualification: string | null
  consultationFee: number | null
}

export interface DoctorProfile extends DoctorDetails {
  id: string
  fullName: string
  hasSignature: boolean
}

export type MessageStatus = 'PENDING' | 'SENDING' | 'SENT' | 'DELIVERED' | 'READ' | 'FAILED' | 'SKIPPED'

export interface Message {
  id: string
  channel: PatientChannel | 'SMS'
  recipient: string | null // null if the patient had no address
  template: string
  status: MessageStatus
  errorCode: string | null
  errorMessage: string | null
  attempts: number
  createdAt: string
}

export interface ClinicSummary {
  from: string
  to: string
  totalVisits: number
  uniquePatients: number
  doctors: { doctorId: string; doctorName: string; visits: number; uniquePatients: number; fees: number }[]
  topDiagnoses: Count[]
  messages: { sent: number; delivered: number; failed: number; skipped: number }
  consultationFees: number
}
