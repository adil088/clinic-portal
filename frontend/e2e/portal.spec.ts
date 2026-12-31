import { expect, test, type APIRequestContext, type Page } from '@playwright/test'
import { API, appCode, call, PASSWORD, roleOf, setUpAdmin } from './twoStep'

const MAIL = 'http://localhost:18025/api/v1'

/** Each test gets its own clinic. */
async function newClinic(request: APIRequestContext) {
  const tag = crypto.randomUUID().slice(0, 8)
  await call(request, 'POST', '/admin/clinics', {
    clinic: { name: `Clinic ${tag}`, type: 'CLINIC' },
    admin: { fullName: 'Admin', email: `admin-${tag}@test.local`, password: PASSWORD },
  }, process.env.ROOT_TOKEN)
  const { token: admin, secret } = await setUpAdmin(request, `admin-${tag}@test.local`)
  const doctor = `doctor-${tag}@test.local`
  const desk = `desk-${tag}@test.local`
  await call(request, 'POST', '/clinic/users', { fullName: 'Dr. Asha Mehta', email: doctor, password: PASSWORD, role: 'DOCTOR', doctor: { registrationNo: 'MH-1' } }, admin)
  await call(request, 'POST', '/clinic/users', { fullName: 'Front Desk', email: desk, password: PASSWORD, role: 'RECEPTIONIST' }, admin)
  return { doctor, desk, admin: `admin-${tag}@test.local`, secret }
}

const emailOf = (phone: string) => `patient-${phone}@test.local`

/** What arrived at the address, newest first. */
async function inbox(request: APIRequestContext, address: string, count: number) {
  let ids: string[] = []
  await expect(async () => {
    const found = await (await request.get(`${MAIL}/search`, { params: { query: `to:${address}` } })).json()
    ids = found.messages.map((m: { ID: string }) => m.ID)
    expect(ids).toHaveLength(count)
  }).toPass({ timeout: 20_000 })
  return Promise.all(ids.map(async (id) => (await request.get(`${MAIL}/message/${id}`)).json()))
}

const newPhone = () => `9${String(Math.floor(Math.random() * 1e9)).padStart(9, '0')}`

async function signIn(page: Page, email: string, home = 'Patients', code?: string) {
  await page.goto(`/login/${roleOf(email)}`)
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  if (code) {
    await page.getByLabel('Code', { exact: true }).fill(code)
    await page.getByRole('button', { name: 'Continue' }).click()
  }
  await expect(page.getByRole('heading', { name: home, exact: true })).toBeVisible()
}

async function register(page: Page, phone: string, name: string, consent = true) {
  await page.getByLabel('Search by name or phone').fill(phone)
  await expect(page.getByText('No patient of this clinic matches')).toBeVisible()
  await page.getByRole('link', { name: 'Register patient' }).click()
  await expect(page.getByLabel('Mobile number')).toHaveValue(phone)
  await page.getByLabel('Full name').fill(name)
  await page.getByLabel('Date of birth').fill('1988-04-12')
  await page.getByLabel('Sex').selectOption('MALE')
  if (consent) {
    await page.getByLabel('Email', { exact: true }).fill(emailOf(phone))
    await page.getByRole('checkbox').check()
  }
  await page.getByRole('button', { name: 'Register' }).click()
}

const noSideScroll = async (page: Page) =>
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)

test('doctor registers a patient, records a visit, and edits it', async ({ page, request }, info) => {
  const shot = (name: string) => page.screenshot({ path: `test-results/shots/${info.project.name}-${name}.png`, fullPage: true })
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  const phone = newPhone()
  await register(page, phone, 'Ravi Kumar')
  await expect(page.getByRole('heading', { name: 'Ravi Kumar' })).toBeVisible()
  await expect(page.getByText('Emails are on')).toBeVisible()

  await page.getByRole('button', { name: 'Edit allergies and conditions' }).click()
  await page.getByLabel('Allergies').fill('Penicillin')
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.locator('dd', { hasText: 'Penicillin' })).toBeVisible()
  await shot('patient')

  await page.getByRole('link', { name: 'New visit' }).click()
  await expect(page.getByText('Penicillin')).toBeVisible()
  await page.getByLabel('Complaint').fill('Fever for 3 days')
  await page.getByLabel('BP (mmHg)').fill('128/84')
  await page.getByLabel('Add a diagnosis').fill('deng')
  await page.getByRole('option', { name: /Dengue fever/ }).click()
  await page.getByLabel('Add a diagnosis').fill('Dehydration')
  await page.getByLabel('Add a diagnosis').press('Enter')
  const first = page.getByRole('group', { name: 'Medicine 1' })
  await first.getByRole('combobox', { name: 'Medicine' }).fill('dolo')
  await expect(page.getByRole('option', { name: /Dolo 650/ })).toBeVisible()
  await first.getByRole('combobox', { name: 'Medicine' }).press('ArrowDown')
  await first.getByRole('combobox', { name: 'Medicine' }).press('Enter')
  await expect(first.getByRole('combobox', { name: 'Medicine' })).toHaveValue('Dolo 650 (650 mg)')
  await first.getByLabel('Dose').fill('1 tablet')

  // a half-filled medicine is refused and the first problem gets the focus
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(first.getByLabel('Frequency')).toBeFocused()
  await first.getByLabel('Frequency').fill('1-0-1')
  await first.getByLabel('When').selectOption('AFTER_FOOD')
  await first.getByLabel('Days').fill('20')
  await expect(page.locator('[aria-invalid="true"]')).toHaveCount(0)
  await noSideScroll(page)
  await shot('visit-form')
  await page.getByRole('button', { name: 'Save visit' }).click()

  await expect(page.getByText('on its way to the patient by email')).toBeVisible()
  await expect(page.getByText('Follow-up reminder:')).toBeVisible()
  await expect(page.getByText('Dengue fever, Dehydration')).toBeVisible()
  await expect(page.getByText('Dolo 650 (650 mg)')).toBeVisible()
  await noSideScroll(page)
  await shot('visit')

  const link = page.waitForResponse((r) => r.url().endsWith('/pdf'))
  const popup = page.waitForEvent('popup')
  await page.getByRole('button', { name: 'Open PDF' }).click()
  await popup
  const pdf = await request.get((await (await link).json()).data.url)
  expect((await pdf.body()).subarray(0, 5).toString()).toBe('%PDF-')

  const [email] = await inbox(request, emailOf(phone), 1)
  expect(email.From.Name).toMatch(/^Clinic /)
  expect(email.Text).toContain('Hello Ravi Kumar,')
  expect(email.Text).toContain('To stop these emails, tell the clinic.')
  expect(email.Text).not.toContain('Dengue') // others may read the mailbox too
  const attached = await request.get(`${MAIL}/message/${email.ID}/part/${email.Attachments[0].PartID}`)
  expect((await attached.body()).subarray(0, 5).toString()).toBe('%PDF-')

  await page.getByRole('link', { name: 'Edit visit' }).click()
  await expect(page.getByLabel('Complaint')).toHaveValue('Fever for 3 days')
  await page.getByLabel('Days').fill('10')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByRole('heading', { name: 'Prescription (revised)' })).toBeVisible()
  await expect(page.getByText('10 days')).toBeVisible()
  await page.getByRole('button', { name: 'Send again by email' }).click()
  await expect(page.getByText('is being sent again')).toBeVisible()
  await inbox(request, emailOf(phone), 3)

  await page.getByRole('link', { name: 'Patients' }).click()
  await page.getByLabel('Search by name or phone').fill('ravi')
  await page.getByRole('link', { name: /Ravi Kumar/ }).click()
  await expect(page.getByRole('link', { name: /Dengue fever/ })).toHaveCount(1)
})

test('stays signed in after a reload and in a second tab, and signs out everywhere', async ({ page, context, request }) => {
  const { doctor } = await newClinic(request)
  await page.goto('/login/doctor')
  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill('wrong-password')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('Email or password is wrong')
  await signIn(page, doctor)
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
  const second = await context.newPage()
  // both tabs refresh at once: each refresh token works only once, so they have to take turns
  await Promise.all([second.goto('/'), page.reload()])
  await expect(second.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
  await second.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByLabel('Email')).toBeVisible()
  await page.reload()
  await expect(page.getByLabel('Email')).toBeVisible()
})

test('a lost answer while renewing the session does not sign out', async ({ page, request }) => {
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  await page.route('**/api/v1/auth/refresh', async (route) => {
    await route.fetch()
    await route.abort()
  }, { times: 1 })
  await page.reload()
  await expect(page.getByText('Cannot reach the server')).toBeVisible()
  await page.getByRole('button', { name: 'Try again' }).click()
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
})

test('only the same person comes back to the page that was open', async ({ page, request }) => {
  const { doctor, desk } = await newClinic(request)
  const enter = async (email: string) => {
    await page.getByLabel('Email').fill(email)
    await page.getByLabel('Password').fill(PASSWORD)
    await page.getByRole('button', { name: 'Sign in' }).click()
  }
  await signIn(page, doctor)
  await page.getByRole('link', { name: 'Reminders' }).click()
  await expect(page.getByRole('heading', { name: 'Reminders' })).toBeVisible()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await enter(doctor)
  await expect(page.getByRole('heading', { name: 'Reminders' })).toBeVisible()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await page.getByRole('link', { name: 'Choose another sign-in' }).click()
  await page.getByRole('link', { name: /^Receptionist/ }).click()
  await enter(desk)
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
})

test('an unsaved visit is protected, and failures keep the text', async ({ page, request }) => {
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  await register(page, newPhone(), 'Sita Devi', false)
  await page.getByRole('link', { name: 'New visit' }).click()
  await page.getByLabel('Complaint').fill('खांसी')
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('Use English letters')).toBeVisible()
  await page.getByLabel('Complaint').fill('Cough')

  await page.getByRole('link', { name: 'Patients' }).click()
  await page.getByRole('button', { name: 'Keep writing' }).click()
  await expect(page.getByLabel('Complaint')).toHaveValue('Cough')

  await page.route('**/api/v1/visits', (route) => route.abort())
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('Cannot reach the server')).toBeVisible()
  await expect(page.getByLabel('Complaint')).toHaveValue('Cough')
  await page.unroute('**/api/v1/visits')

  // an expired access token is renewed in the background
  let expired = false
  await page.route('**/api/v1/visits', (route) => {
    if (expired) return route.continue()
    expired = true
    return route.fulfill({ status: 401, json: { success: false, error: { code: 'UNAUTHORIZED', message: 'expired' } } })
  })
  const medicine = page.getByRole('group', { name: 'Medicine 1' })
  await medicine.getByRole('combobox', { name: 'Medicine' }).fill('Honey')
  await medicine.getByLabel('Frequency').fill('sos')
  await medicine.getByLabel('Days').fill('3')
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('was not sent by email')).toBeVisible()
})

test('saving again after a lost answer records the visit once', async ({ page, request }) => {
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  const phone = newPhone()
  await register(page, phone, 'Ravi Kumar', false)
  await page.getByRole('link', { name: 'New visit' }).click()
  await page.getByLabel('Complaint').fill('Fever')
  let lost = false
  await page.route('**/api/v1/visits', async (route) => {
    if (lost) return route.continue()
    lost = true
    await route.fetch()
    await route.abort()
  })
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('Cannot reach the server')).toBeVisible()
  await page.getByLabel('Complaint').fill('Fever and cough')
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('Visit saved')).toBeVisible()
  await page.getByRole('link', { name: 'Patient', exact: true }).click()
  await expect(page.getByText('Fever and cough')).toHaveCount(1)
  await expect(page.getByText('Fever', { exact: true })).toHaveCount(0)
})

test('fields refuse wrong input while typing', async ({ page, request }, info) => {
  const { desk } = await newClinic(request)
  await signIn(page, desk)
  await page.getByLabel('Search by name or phone').fill('Nobody Here')
  await expect(page.getByText('No patient of this clinic matches')).toBeVisible()
  // clicked before the new search has started: the form gets what is in the box, not the search before
  await page.getByLabel('Search by name or phone').fill('9876500123')
  await page.getByRole('link', { name: 'Register patient' }).click()
  const phone = page.getByLabel('Mobile number')
  await expect(phone).toHaveValue('9876500123')
  await phone.fill('')
  await phone.pressSequentially('5')
  await expect(page.getByText('starts with 6, 7, 8 or 9')).toBeVisible()
  await phone.fill('')
  await phone.pressSequentially('98765x432101')
  await expect(phone).toHaveValue('9876543210')
  await expect(page.getByText('A mobile number has only 10 digits')).toBeVisible()
  // a refused key leaves the cursor in its place
  await phone.press('Home')
  await phone.press('ArrowRight')
  await phone.press('a')
  await expect(page.getByText('Only digits')).toBeVisible()
  await phone.press('Delete')
  await expect(phone).toHaveValue('976543210')
  await page.getByLabel('Full name').pressSequentially('Ravi2')
  await expect(page.getByLabel('Full name')).toHaveValue('Ravi')
  await expect(page.getByText('Enter a 10-digit mobile number')).toBeVisible() // left unfinished
  await page.getByLabel('Date of birth').fill('2999-01-01')
  await expect(page.getByText('Cannot be in the future')).toBeVisible()
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-live-errors.png`, fullPage: true })
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page.getByRole('heading', { name: 'Register patient' })).toBeVisible()
})

test('emails need an address and the consent of the patient', async ({ page, request }) => {
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  await page.getByRole('link', { name: 'Register patient' }).click()
  await page.getByLabel('Mobile number').fill(newPhone())
  await page.getByLabel('Full name').fill('Sita Devi')
  await page.getByRole('checkbox').check()
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page.getByText('Enter the email address, or remove the tick below')).toBeVisible()
  await page.getByRole('checkbox').uncheck()
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page.getByText('Emails are off')).toBeVisible()
  await page.getByRole('button', { name: 'Patient agrees, turn on' }).click()
  await expect(page.getByText('Emails are on')).toBeVisible()
  await expect(page.getByText('No email address is recorded')).toBeVisible()
  await page.getByRole('link', { name: 'Add it' }).click()
  await page.getByLabel('Email').fill('sita@test.local')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('sita@test.local', { exact: true })).toBeVisible()
  await expect(page.getByText('No email address is recorded')).toHaveCount(0)
  await noSideScroll(page)
})

test('receptionist registers patients but sees no medical data', async ({ page, request }) => {
  const { desk } = await newClinic(request)
  await signIn(page, desk)
  await register(page, newPhone(), 'Desk Patient')
  await expect(page.getByText('Desk Patient is registered as CLN-000001')).toBeVisible()
  await page.getByLabel('Search by name or phone').fill('desk')
  await expect(page.getByText('CLN-000001', { exact: false }).last()).toBeVisible()
  await expect(page.getByRole('link', { name: /Desk Patient/ })).toHaveCount(1) // only the correction, no profile
  await expect(page.getByRole('link', { name: 'Correct details of Desk Patient' })).toBeVisible()
})

test('reception and doctor correct the details of a patient', async ({ page, request }, info) => {
  const shot = (name: string) => page.screenshot({ path: `test-results/shots/${info.project.name}-${name}.png`, fullPage: true })
  const { desk, doctor } = await newClinic(request)
  await signIn(page, desk)
  await register(page, newPhone(), 'Rvai Kumar')
  await page.getByLabel('Search by name or phone').fill('rvai')
  await expect(page.getByRole('link', { name: 'Correct details of Rvai Kumar' })).toBeVisible()
  await shot('desk-search')
  await page.getByRole('link', { name: 'Correct details of Rvai Kumar' }).click()
  await expect(page.getByLabel('Full name')).toHaveValue('Rvai Kumar')
  await expect(page.getByLabel('Date of birth')).toHaveValue('1988-04-12')
  await expect(page.getByLabel('Sex')).toHaveValue('MALE')

  await page.getByLabel('Mobile number').fill('98765')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('Enter a 10-digit mobile number')).toBeVisible()
  const phone = newPhone()
  await page.getByLabel('Mobile number').fill(phone)
  await expect(page.getByText('Enter a 10-digit mobile number')).toBeHidden()
  await page.getByLabel('Full name').fill('Ravi Kumar')
  await noSideScroll(page)
  await shot('correct-patient')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('The details of Ravi Kumar (CLN-000001) are saved.')).toBeVisible()

  // the same person cannot be there twice
  await register(page, newPhone(), 'Second Patient')
  await page.getByLabel('Search by name or phone').fill('second')
  await page.getByRole('link', { name: 'Correct details of Second Patient' }).click()
  await page.getByLabel('Mobile number').fill(phone)
  await page.getByLabel('Full name').fill('Ravi Kumar')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByRole('alert')).toContainText('CLN-000001 already has this name and number')
  await page.getByRole('button', { name: 'Sign out' }).click()

  await signIn(page, doctor)
  await page.getByLabel('Search by name or phone').fill(phone)
  await page.getByRole('link', { name: /Ravi Kumar/ }).click()
  await page.getByRole('button', { name: 'Edit allergies and conditions' }).click()
  await page.getByLabel('Blood group').selectOption('O+')
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('O+', { exact: true })).toBeVisible()
  await page.getByRole('link', { name: 'Correct details' }).click()
  await page.getByLabel('Full name').fill('Ravi K Kumar')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByRole('heading', { name: 'Ravi K Kumar' })).toBeVisible()
  await expect(page.getByText('O+', { exact: true })).toBeVisible() // a correction leaves it alone
  await shot('patient-corrected')
})

test('doctor moves and cancels a reminder; reception sees who asked for a new date', async ({ page, request }, info) => {
  const { doctor, desk } = await newClinic(request)
  const token = (await call(request, 'POST', '/auth/login/doctor', { email: doctor, password: PASSWORD })).accessToken
  await call(request, 'POST', '/visits', {
    patient: { phone: newPhone(), fullName: 'Ravi Kumar', email: 'ravi@test.local', messageConsent: true }, visitType: 'NEW',
    prescription: { items: [{ medicineName: 'Metformin', frequency: '1-0-1', durationDays: 30 }] },
  }, token)
  await signIn(page, doctor)
  await page.getByRole('link', { name: 'Reminders' }).click()
  // the queue worker creates the reminder a moment after the visit is saved
  await expect(async () => {
    await page.reload()
    await expect(page.getByRole('link', { name: 'Ravi Kumar' })).toBeVisible({ timeout: 1500 })
  }).toPass({ timeout: 20_000 })
  await page.getByRole('button', { name: 'Change time' }).click()
  await page.getByLabel('Send at').fill('2020-01-01T10:00')
  await page.getByRole('button', { name: 'Save time' }).click()
  await expect(page.getByText('Choose a time in the future')).toBeVisible()
  const year = new Date().getFullYear() + 1
  await page.getByLabel('Send at').fill(`${year}-03-05T11:30`)
  await page.getByRole('button', { name: 'Save time' }).click()
  await expect(page.getByText(new RegExp(`05 Mar ${year}, 11:30`))).toBeVisible()
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-reminders.png`, fullPage: true })

  await page.getByRole('button', { name: 'Cancel reminder' }).click()
  await page.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(page.getByText('No upcoming reminders')).toBeVisible()
  await page.getByLabel('Show').selectOption('CANCELLED')
  await expect(page.getByText('Cancelled by the doctor')).toBeVisible()

  await page.getByRole('button', { name: 'Sign out' }).click()
  await signIn(page, desk)
  await expect(page.getByRole('link', { name: 'Reports' })).toHaveCount(0)
  await page.route('**/api/v1/reminders?*status=RESCHEDULE_REQUESTED*', (route) => route.fulfill({ json: { success: true, error: null, data: {
    items: [{ id: 'r1', patientId: 'p1', patientName: 'Sita Devi', patientPhone: '+919876543210', doctorId: 'd1', doctorName: 'Dr. Asha Mehta',
      visitId: 'v1', dueDate: '2026-12-30', scheduledAt: '2026-12-28T04:30:00Z', status: 'RESCHEDULE_REQUESTED', sentAt: '2026-12-28T04:31:00Z', cancelReason: null }],
    page: 0, size: 20, totalElements: 1, totalPages: 1 } } }))
  await page.getByRole('link', { name: 'Reminders' }).click()
  await page.getByRole('button', { name: /1 patient asked for another date/ }).click()
  await expect(page.getByText('Sita Devi')).toBeVisible()
  await expect(page.getByRole('link', { name: '+919876543210' })).toHaveAttribute('href', 'tel:+919876543210')
  await expect(page.getByRole('button', { name: 'Change time' })).toHaveCount(0)
})

test('monthly report shows the numbers and downloads', async ({ page, request }, info) => {
  const { doctor } = await newClinic(request)
  const token = (await call(request, 'POST', '/auth/login/doctor', { email: doctor, password: PASSWORD })).accessToken
  const visits: [string, string, string][] = [['Ravi', 'Dengue', 'Dolo'], ['Sita', 'Dengue', 'Dolo'], ['Aman', 'Viral fever with a very long description of the findings', 'ORS']]
  for (const [fullName, freeText, medicineName] of visits) {
    await call(request, 'POST', '/visits', {
      patient: { phone: newPhone(), fullName, gender: 'MALE', dateOfBirth: '1990-01-01' }, visitType: 'NEW',
      diagnoses: [{ freeText, primary: true }], prescription: { items: [{ medicineName, frequency: 'SOS', durationDays: 3 }] },
    }, token)
  }
  await signIn(page, doctor)
  await page.getByRole('link', { name: 'Reports' }).click()
  await expect(page.locator('.stats div', { hasText: 'Visits' }).first()).toContainText('3')
  await expect(page.getByRole('row', { name: /Dengue/ })).toContainText('66.7%')
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-report.png`, fullPage: true })
  for (const [button, start] of [['Download PDF', '%PDF'], ['Download Excel', 'PK']] as const) {
    const download = page.waitForEvent('download')
    await page.getByRole('button', { name: button }).click()
    const file = await (await download).createReadStream()
    const chunks: Buffer[] = []
    for await (const chunk of file) chunks.push(chunk as Buffer)
    expect(Buffer.concat(chunks).toString('latin1').startsWith(start)).toBe(true)
  }
  await expect(page.getByRole('button', { name: 'Recalculate' })).toHaveCount(0)
  await page.getByRole('button', { name: 'Previous month' }).click()
  await expect(page.getByText('No visits in this month')).toBeVisible()
  await page.getByRole('button', { name: 'Recalculate' }).click()
  await expect(page.getByText('The report is up to date')).toBeVisible()
})

test('super admin adds a clinic, its admin adds staff, and access can be taken away', async ({ page, request }, info) => {
  const shot = (name: string) => page.screenshot({ path: `test-results/shots/${info.project.name}-${name}.png`, fullPage: true })
  const tag = crypto.randomUUID().slice(0, 8)
  const signOut = () => page.getByRole('button', { name: 'Sign out' }).click()
  const codes = process.env.ROOT_CODES!.split(' ').slice(info.project.name === 'phone' ? 5 : 0)
  await signIn(page, 'admin@medconnect.local', 'Clinics', codes[0])
  await page.getByRole('button', { name: 'Add clinic' }).click()
  await page.getByLabel('Clinic name').fill(`City Clinic ${tag}`)
  await page.getByLabel('City').fill('Pune')
  await page.getByLabel('Admin name').fill('Neha Shah')
  await page.getByLabel('Admin email').fill(`neha-${tag}@test.local`)
  await page.getByRole('button', { name: 'Suggest a password' }).click()
  const password = await page.getByLabel('First password').inputValue()
  await noSideScroll(page)
  await shot('add-clinic')
  await page.getByRole('button', { name: 'Add clinic' }).click()
  await expect(page.getByText(`City Clinic ${tag} is ready`)).toBeVisible()
  await expect(page.getByRole('listitem').filter({ hasText: tag })).toBeVisible()
  await signOut()
  await page.getByRole('link', { name: 'Choose another sign-in' }).click()
  await page.getByRole('link', { name: /^Clinic admin/ }).click()

  // the first sign-in of an admin sets up the authenticator app
  const passwordStep = async () => {
    await page.getByLabel('Email').fill(`neha-${tag}@test.local`)
    await page.getByLabel('Password').fill(password)
    await page.getByRole('button', { name: 'Sign in' }).click()
  }
  await passwordStep()
  await expect(page.getByRole('heading', { name: 'Set up two-step sign-in' })).toBeVisible()
  await expect(page.getByRole('img', { name: 'Code to scan' })).toBeVisible()
  await noSideScroll(page)
  await shot('two-step-setup')
  let secret = await page.locator('.key').innerText()
  await page.getByLabel('Code', { exact: true }).fill('12a')
  await expect(page.getByText('Only digits')).toBeVisible()
  await page.getByLabel('Code', { exact: true }).fill('000000')
  await page.getByRole('button', { name: 'Continue' }).click()
  await expect(page.getByRole('alert')).toContainText('The code is wrong')
  await page.getByLabel('Code', { exact: true }).fill(appCode(secret))
  await page.getByRole('button', { name: 'Continue' }).click()
  await expect(page.locator('.codes li')).toHaveCount(10)
  const recovery = await page.locator('.codes li').first().innerText()
  await noSideScroll(page)
  await shot('recovery-codes')
  await page.getByRole('button', { name: 'Open the portal' }).click()
  await expect(page.getByRole('heading', { name: 'Save your recovery codes' })).toBeVisible() // not confirmed yet
  await page.getByLabel('I have saved these codes').check()
  await page.getByRole('button', { name: 'Open the portal' }).click()
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible()

  // a new phone: the account page starts the setup again
  await page.getByRole('link', { name: /Neha Shah .*account/ }).click()
  await expect(page.getByText('10 recovery codes are left')).toBeVisible()
  await page.getByLabel('Current code').fill(recovery)
  await noSideScroll(page)
  await shot('two-step-account')
  await page.getByRole('button', { name: 'Set up again' }).click()
  await expect(page.getByText('Sign in to set up two-step sign-in again')).toBeVisible()
  await passwordStep()
  const oldSecret = secret
  secret = await page.locator('.key').innerText()
  expect(secret).not.toBe(oldSecret)
  await page.getByLabel('Code', { exact: true }).fill(appCode(secret))
  await page.getByRole('button', { name: 'Continue' }).click()
  await page.getByLabel('I have saved these codes').check()
  await page.getByRole('button', { name: 'Open the portal' }).click()
  await expect(page.getByRole('heading', { name: 'Neha Shah' })).toBeVisible()
  await page.getByRole('link', { name: 'Staff', exact: true }).click()
  await page.getByRole('button', { name: 'Add person' }).click()
  await page.getByLabel('Full name').fill('Dr. Vikram Rao')
  await page.getByLabel('Email').fill(`rao-${tag}@test.local`)
  await page.getByLabel('First password').fill('short')
  await page.getByRole('button', { name: 'Add', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Add person' })).toBeVisible() // refused: no registration number, short password
  await page.getByLabel('Medical registration number').fill('MH-777')
  await page.getByLabel('First password').fill(PASSWORD)
  await noSideScroll(page)
  await shot('add-person')
  await page.getByRole('button', { name: 'Add', exact: true }).click()
  await expect(page.getByText(`Dr. Vikram Rao can now sign in`)).toBeVisible()
  await page.getByRole('button', { name: 'Add person' }).click()
  await page.getByLabel('Role').selectOption('RECEPTIONIST')
  await expect(page.getByLabel('Medical registration number')).toHaveCount(0)
  await page.getByLabel('Full name').fill('Front Desk')
  await page.getByLabel('Email').fill(`rao-${tag}@test.local`)
  await page.getByLabel('First password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Add', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('already registered')
  await page.getByLabel('Email').fill(`front-${tag}@test.local`)
  await page.getByRole('button', { name: 'Add', exact: true }).click()
  const desk = page.getByRole('listitem').filter({ hasText: 'Front Desk' })
  await desk.getByRole('button', { name: 'Disable' }).click()
  await desk.getByRole('button', { name: 'Yes, disable' }).click()
  await expect(desk.getByText('Disabled')).toBeVisible()
  await expect(page.getByText('can now sign in')).toHaveCount(0)
  await expect(page.getByRole('listitem').filter({ hasText: '(you)' }).getByRole('button')).toHaveCount(0)
  await noSideScroll(page)
  await shot('staff')
  await signOut()
  await signIn(page, `rao-${tag}@test.local`)
  await signOut()

  const refused = async (email: string) =>
    expect((await request.post(`${API}/auth/login/${roleOf(email)}`, { data: { email, password: PASSWORD } })).status()).toBe(403)
  await refused(`front-${tag}@test.local`)
  await signIn(page, 'admin@medconnect.local', 'Clinics', codes[1])
  const clinic = page.getByRole('listitem').filter({ hasText: tag })
  await clinic.getByRole('button', { name: 'Admin lost phone' }).click()
  await clinic.getByLabel('Email of the clinic admin').fill(`rao-${tag}@test.local`) // a doctor
  await clinic.getByRole('button', { name: 'Reset two-step sign-in' }).click()
  await expect(clinic.getByRole('alert')).toContainText('Clinic admin with this email')
  await clinic.getByLabel('Email of the clinic admin').fill(`neha-${tag}@test.local`)
  await noSideScroll(page)
  await shot('two-step-reset')
  await clinic.getByRole('button', { name: 'Reset two-step sign-in' }).click()
  await expect(clinic.getByText('sets up a new phone at the next sign-in')).toBeVisible()
  const again = await call(request, 'POST', '/auth/login/clinic-admin', { email: `neha-${tag}@test.local`, password })
  expect(again.setup.secret).toBeTruthy()
  await clinic.getByRole('button', { name: 'Suspend' }).click()
  await clinic.getByRole('button', { name: 'Yes, suspend' }).click()
  await expect(clinic.getByText('Suspended')).toBeVisible()
  await refused(`rao-${tag}@test.local`)
  await clinic.getByRole('button', { name: 'Activate' }).click()
  await clinic.getByRole('button', { name: 'Yes, activate' }).click()
  await expect(clinic.getByRole('button', { name: 'Suspend' })).toBeVisible()
  await page.goto('/staff') // not for this role
  await expect(page.getByRole('heading', { name: 'Clinics' })).toBeVisible()
})

test('clinic admin changes settings and follows up messages; doctor sets signature and password', async ({ page, request }, info) => {
  const shot = (name: string) => page.screenshot({ path: `test-results/shots/${info.project.name}-${name}.png`, fullPage: true })
  const { admin, doctor, secret } = await newClinic(request)
  const token = (await call(request, 'POST', '/auth/login/doctor', { email: doctor, password: PASSWORD })).accessToken
  await call(request, 'POST', '/visits', {
    patient: { phone: newPhone(), fullName: 'Ravi Kumar' }, visitType: 'NEW', diagnoses: [{ freeText: 'Dengue', primary: true }],
    prescription: { items: [{ medicineName: 'Dolo', frequency: 'SOS', durationDays: 3 }] },
  }, token)
  await signIn(page, admin, 'Overview', appCode(secret, 1))
  await expect(page.getByRole('row', { name: /Asha Mehta/ })).toContainText('1')
  await noSideScroll(page)
  await shot('overview')
  await page.getByRole('button', { name: 'Last 7 days' }).click()
  await expect(page.getByRole('button', { name: 'Last 7 days' })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.locator('.stats div', { hasText: 'Visits' }).first()).toContainText('1')

  await page.getByRole('link', { name: 'Clinic', exact: true }).click()
  await page.getByLabel('Clinic name').fill('सिटी क्लिनिक')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByLabel('Clinic name')).toBeFocused()
  await expect(page.getByText('Clinic details saved')).toHaveCount(0)
  await page.getByLabel('Clinic name').fill('Sunrise Clinic')
  await page.getByLabel('Clinic phone').fill('2553 1234')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('a landline needs its area code')).toBeVisible()
  await expect(page.getByText('Clinic details saved')).toHaveCount(0)
  await page.getByLabel('Clinic phone').fill('(020) 2553-1234')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('Clinic details saved')).toBeVisible()
  await page.getByLabel('Remind this many days before').fill('3')
  await page.getByLabel('No reminders from').selectOption('21')
  await page.getByLabel(/Print the diagnosis/).check()
  await page.getByRole('button', { name: 'Save settings' }).click()
  await expect(page.getByText('Settings saved')).toBeVisible()
  await page.reload()
  await expect(page.getByLabel('Clinic name')).toHaveValue('Sunrise Clinic')
  await expect(page.getByLabel('Clinic phone')).toHaveValue('2025531234')
  await expect(page.getByLabel('Remind this many days before')).toHaveValue('3')
  await expect(page.getByLabel('No reminders from')).toHaveValue('21')
  await expect(page.getByLabel(/Print the diagnosis/)).toBeChecked()
  await expect(page.getByLabel(/Send prescriptions/)).toBeChecked()
  await noSideScroll(page)
  await shot('clinic')

  await page.getByRole('link', { name: 'Messages', exact: true }).click()
  await expect(page.getByText('No failed messages')).toBeVisible()
  await page.getByLabel('Show').selectOption('SKIPPED')
  await expect(page.getByText('The patient has not agreed to these messages')).toBeVisible({ timeout: 15_000 })
  await page.getByRole('button', { name: 'Send again' }).click()
  await expect(page.getByText('Still not sent')).toBeVisible()
  await noSideScroll(page)
  await shot('messages')
  await page.getByRole('button', { name: 'Sign out' }).click()

  await signIn(page, doctor)
  await page.getByRole('link', { name: /Dr\. Asha Mehta .*account/ }).click()
  await page.getByLabel('Consultation fee (₹)').fill('500')
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('Doctor details saved')).toBeVisible()
  await page.getByLabel('Signature image').setInputFiles({ name: 'x.png', mimeType: 'image/png', buffer: Buffer.from('not an image') })
  await expect(page.getByText('This file cannot be read')).toBeVisible()
  // larger than the upload limit, like a phone photo
  const photo = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 1200
    const context = canvas.getContext('2d')!
    const data = context.createImageData(1200, 1200)
    for (let i = 0; i < data.data.length; i++) data.data[i] = Math.random() * 256
    context.putImageData(data, 0, 0)
    return canvas.toDataURL('image/png').split(',')[1]!
  })
  await page.getByLabel('Signature image').setInputFiles({ name: 'photo.png', mimeType: 'image/png', buffer: Buffer.from(photo, 'base64') })
  await expect(page.getByText('Your signature is printed on new prescriptions')).toBeVisible()
  await noSideScroll(page)
  await shot('account')

  await page.getByLabel('Current password').fill(PASSWORD)
  await page.getByLabel('New password', { exact: true }).fill('Another#54321')
  await page.getByLabel('Repeat new password').fill('Another#54322')
  await page.getByRole('button', { name: 'Change password' }).click()
  await expect(page.getByText('The two new passwords differ')).toBeVisible()
  await page.getByLabel('Repeat new password').fill('Another#54321')
  await page.getByRole('button', { name: 'Change password' }).click()
  await expect(page.getByText('Password changed. Sign in with the new one.')).toBeVisible()
  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill('Another#54321')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('link', { name: /Dr\. Asha Mehta .*account/ })).toBeVisible()
})

test('a forgotten password is replaced with an emailed code, even after too many wrong tries', async ({ page, request }, info) => {
  const { doctor } = await newClinic(request)
  await page.goto('/login/doctor')
  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill('not-it')
  for (let i = 0; i < 5; i++) {
    const answer = page.waitForResponse('**/auth/login/doctor')
    await page.getByRole('button', { name: 'Sign in' }).click()
    expect((await answer).status()).toBe(401)
  }
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('Too many failed logins')

  await page.getByRole('link', { name: 'Forgot password?' }).click()
  await expect(page.getByLabel('Email')).toHaveValue(doctor)
  await page.getByRole('button', { name: 'Email me a code' }).click()
  await expect(page.getByRole('heading', { name: 'Set a new password' })).toBeVisible()
  let code = ''
  await expect(async () => {
    const found = await (await request.get(`${MAIL}/search`, { params: { query: `to:${doctor}` } })).json()
    code = /\d{8}/.exec(found.messages[0].Snippet)![0]
  }).toPass({ timeout: 10_000 })

  await page.getByLabel('Code from the email').fill(code === '00000000' ? '11111111' : '00000000')
  await page.getByLabel('New password', { exact: true }).fill('Another#54321')
  await page.getByLabel('Repeat new password').fill('Another#54322')
  await expect(page.getByText('The two new passwords differ')).toBeVisible()
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-reset.png`, fullPage: true })
  await page.getByLabel('Repeat new password').fill('Another#54321')
  await page.getByRole('button', { name: 'Save new password' }).click()
  await expect(page.getByRole('alert')).toContainText('The code is wrong or has expired')
  await page.getByLabel('Code from the email').fill(code)
  await page.getByRole('button', { name: 'Save new password' }).click()
  await expect(page.getByText('Password changed. Sign in with the new one.')).toBeVisible()
  await page.screenshot({ path: `test-results/shots/${info.project.name}-login.png`, fullPage: true })
  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill('Another#54321')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
})

test('injected scripts cannot run or send data away', async ({ page }) => {
  await page.goto('/login')
  const result = await page.evaluate(async () => {
    const script = document.createElement('script')
    script.textContent = 'window.injected = true'
    document.head.append(script)
    const sent = await fetch('https://example.com/', { mode: 'no-cors' }).then(() => true, () => false)
    return { ran: 'injected' in window, sent }
  })
  expect(result).toEqual({ ran: false, sent: false })
})

test('a password can be shown while typing, and is hidden again', async ({ page }) => {
  await page.goto('/login/doctor')
  const password = page.getByLabel('Password')
  await password.fill('secret words')
  await expect(password).toHaveAttribute('type', 'password')
  await page.getByRole('button', { name: 'Show password' }).click()
  await expect(password).toHaveAttribute('type', 'text')
  await expect(password).toHaveValue('secret words')
  await page.getByRole('button', { name: 'Hide password' }).click()
  await expect(password).toHaveAttribute('type', 'password')
})

test('10 minutes without activity end the login in all tabs, after a warning', async ({ page, context, request }, info) => {
  const { doctor } = await newClinic(request)
  await context.clock.install()
  await signIn(page, doctor)
  await page.getByRole('link', { name: 'Reminders' }).click()
  await expect(page.getByRole('heading', { name: 'Reminders' })).toBeVisible()
  const warning = page.getByText('Are you still there?')

  await page.clock.fastForward('09:20')
  await expect(warning).toBeVisible()
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-idle.png` })
  await page.getByRole('button', { name: 'Stay signed in' }).click()
  await expect(warning).toBeHidden()

  // a key counts too, and the first 10 minutes no longer do
  await page.clock.fastForward('09:20')
  await expect(warning).toBeVisible()
  await page.keyboard.press('Shift')
  await expect(warning).toBeHidden()

  const second = await context.newPage()
  await second.goto('/')
  await expect(second.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()
  const old = await page.evaluate(() => localStorage.getItem('clinic-portal.refresh'))
  const cancelled = page.waitForResponse('**/auth/logout')
  await page.clock.fastForward('10:01')
  await expect(page.getByText('signed out after 10 minutes without activity')).toBeVisible()
  await expect(second.getByLabel('Email')).toBeVisible()
  await cancelled
  expect((await request.post(`${API}/auth/refresh`, { data: { refreshToken: old } })).status()).toBe(401)

  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Reminders' })).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('clinic-portal.refresh'))).not.toBe(old)
})

test('a browser that was closed for 10 minutes asks for the password', async ({ page, context, request }) => {
  const { doctor } = await newClinic(request)
  await signIn(page, doctor)
  await page.goto('about:blank')
  await context.clock.install({ time: Date.now() + 10 * 60_000 + 1000 })
  await page.goto('/')
  await expect(page.getByText('signed out after 10 minutes without activity')).toBeVisible()
  await page.reload() // said once, not at every reload
  await expect(page.getByLabel('Email')).toBeVisible()
  await expect(page.getByText('signed out after 10 minutes without activity')).toHaveCount(0)
})

test('each role has its own sign-in, and the device remembers the last one', async ({ page, request }, info) => {
  const { doctor, desk } = await newClinic(request)
  await page.goto('/')
  await expect(page.getByText('Who is signing in?')).toBeVisible()
  for (const role of ['Doctor', 'Receptionist', 'Clinic admin', 'Super admin']) {
    await expect(page.getByRole('link', { name: new RegExp(`^${role}`) })).toBeVisible()
  }
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-choose-login.png`, fullPage: true })

  await page.getByRole('link', { name: /^Receptionist/ }).click()
  await expect(page.getByRole('heading', { name: 'Receptionist sign-in' })).toBeVisible()
  await page.getByLabel('Email').fill(doctor)
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('Choose the one for: doctor')
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-wrong-role.png`, fullPage: true })
  await page.getByLabel('Email').fill(desk)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Patients', exact: true })).toBeVisible()

  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByRole('heading', { name: 'Receptionist sign-in' })).toBeVisible()
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Receptionist sign-in' })).toBeVisible()
  await page.getByRole('link', { name: 'Choose another sign-in' }).click()
  await expect(page.getByText('Who is signing in?')).toBeVisible()
  await page.goto('/login/nurse') // no such role
  await expect(page.getByRole('heading', { name: 'Receptionist sign-in' })).toBeVisible()
})

test('all patients of the clinic are listed, 20 on a page, without those of others', async ({ page, request }, info) => {
  const { doctor, desk } = await newClinic(request)
  const other = await newClinic(request)
  const tokenOf = async (email: string) => (await call(request, 'POST', `/auth/login/${roleOf(email)}`, { email, password: PASSWORD })).accessToken
  await signIn(page, doctor)
  await expect(page.getByText('No patients yet')).toBeVisible()

  const token = await tokenOf(desk)
  await call(request, 'POST', '/patients', { phone: newPhone(), fullName: 'Aaa Stranger', messageConsent: false }, await tokenOf(other.desk))
  for (let i = 1; i <= 21; i++) {
    await call(request, 'POST', '/patients', { phone: newPhone(), fullName: `Patient ${String.fromCharCode(64 + i)}`, messageConsent: false }, token)
  }
  await page.reload()
  const list = page.getByRole('main').getByRole('listitem')
  await expect(page.getByRole('heading', { name: 'All patients 21' })).toBeVisible()
  await expect(list).toHaveCount(20)
  await expect(list.first()).toContainText('Patient A')
  await expect(page.getByText('Aaa Stranger')).toHaveCount(0)
  await noSideScroll(page)
  await page.screenshot({ path: `test-results/shots/${info.project.name}-all-patients.png` })
  await page.getByRole('button', { name: 'Next' }).click()
  await expect(list).toHaveCount(1)
  await expect(list).toContainText('Patient U')

  await page.getByLabel('Search by name or phone').fill('patient c') // from the second page, too
  await expect(page.getByRole('heading', { name: 'Found 1' })).toBeVisible()
  await expect(list).toContainText('Patient C')
  await page.getByLabel('Search by name or phone').fill('')
  await expect(page.getByRole('heading', { name: 'All patients 21' })).toBeVisible()
})
