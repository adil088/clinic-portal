# Clinic Portal

A portal for clinics: patients, visits, printed prescriptions, email reminders and monthly reports.
Many clinics can use it, and each sees only its own patients.

**Contents:** [Who does what](#who-does-what) · [Start the portal](#start-the-portal-on-your-computer) ·
[1. Super admin](#step-1-super-admin-signs-in) · [2. Create a clinic](#step-2-create-a-clinic) ·
[3. Clinic admin](#step-3-clinic-admin-signs-in) · [4. Clinic settings](#step-4-check-the-clinic-details-and-settings) ·
[5. Add staff](#step-5-add-doctors-and-receptionists) · [6. Register patients](#step-6-register-a-patient) ·
[7. Record a visit](#step-7-doctor-records-a-visit) · [8. Reminders](#step-8-follow-up-reminders) ·
[9. Reports](#step-9-reports) · [Everyday help](#everyday-help) · [Problems](#when-something-does-not-work)

## Who does what

| Person | Can do | Cannot see |
| --- | --- | --- |
| **Super admin** (owner of the portal) | Create clinics, suspend and activate them | Patients and staff of the clinics |
| **Clinic admin** | Add staff, change clinic settings, see totals and messages | Patients |
| **Doctor** | Register patients, record visits, prescribe, manage reminders, see own reports | Other clinics |
| **Receptionist** | Find and register patients, see reminders | Medical data |

The order is always the same: **super admin creates the clinic → clinic admin adds the staff → receptionist or doctor
registers the patient → doctor records the visit.**

## Start the portal on your computer

Skip this part if someone has given you a web address for the portal.

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/) (running), Java 21 or newer, Maven, and a current
version of Node.js.

**Terminal 1**, from this folder. Wait until a line contains `Started`:

```bash
cd backend
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

**Terminal 2**, from this folder:

```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173**. To stop, press `Ctrl+C` in both terminals. Your data stays.

On your own computer:

- Emails do **not** really go out. Read them at http://localhost:8025, also the ones to patients.
  [Really send emails](#really-send-emails) explains how to change that.
- Use made-up patients only.

### Open it on your phone

The phone must be on the same Wi-Fi as the computer. Start both programs like this instead:

```bash
# terminal 1, in backend
S3_PUBLIC_ENDPOINT=http://$(ipconfig getifaddr en0):5173 mvn spring-boot:run -Dspring-boot.run.profiles=dev

# terminal 2, in frontend
npm run dev:wifi
```

Terminal 2 shows the address for the phone after **Network**, for example `http://192.168.1.12:5173`. `ipconfig` is for a
Mac; elsewhere, put in the computer's address yourself. If the address changes, start both again.

Everybody on this Wi-Fi can then open the portal, and the connection is not encrypted. Do this only at home or in another
network you trust, and only with made-up patients.

### Really send emails

You need a mailbox that allows sending by SMTP. With Gmail, turn on 2-Step Verification for the Google account, create an
**app password** in its security settings, and start the backend like this. After the third line, paste the app password
and press Enter; nothing is shown while you do that.

```bash
export MAIL_HOST=smtp.gmail.com MAIL_PORT=587 MAIL_AUTH=true MAIL_STARTTLS=true
export MAIL_USERNAME=you@gmail.com EMAIL_FROM=you@gmail.com
read -rs MAIL_PASSWORD && export MAIL_PASSWORD
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

From then on emails reach **real people**. Test with your own address first. Never write the password into a file of this
project. Gmail limits how many emails go out per day, so it is for trying out, not for a running clinic.

## Step 1: Super admin signs in

1. Open the portal and choose **Super admin**. On your own computer the first login is:

   | Email | Password |
   | --- | --- |
   | `admin@medconnect.local` | `ChangeMe#12345` |

2. The first time, **Set up two-step sign-in** appears. Install an authenticator app on your phone, such as Google
   Authenticator or Microsoft Authenticator, and scan the square code with it.
3. Enter the 6 digits that the app shows and click **Continue**.
4. **Save the ten recovery codes** somewhere safe, not on the same phone. They are shown only once. Tick
   **I have saved these codes** and click **Open the portal**.

From now on you need your password and the current 6 digits from the app. Each code works once; if one is refused,
wait for the next.

## Step 2: Create a clinic

*Super admin, page **Clinics***

1. Click **Add clinic**.
2. Under **Clinic**, enter the name, type, phone, address and city. They are printed on prescriptions.
3. Choose a **Plan**. For now it is only recorded.
4. Under **Clinic admin**, enter the name and email of the person who will manage this clinic. Every person needs their own email.
5. Click **Suggest a password**, and **write the password down**: it is not shown again.
6. Click **Add clinic**.
7. Give the clinic admin the web address, their email and the password.

To try it yourself, click **Sign out** and continue as the clinic admin.

**Suspend** stops everybody at a clinic from signing in. Nothing is deleted, and **Activate** brings it back.

## Step 3: Clinic admin signs in

Click **Choose another sign-in**, then **Clinic admin**, and sign in with the email and password from step 2. Clinic admins also set up the authenticator app and save their own
recovery codes, exactly as in step 1. If you test with one phone, the app simply shows two entries.

The **Overview** page is empty until the first visits are recorded.

## Step 4: Check the clinic details and settings

*Clinic admin, page **Clinic***

1. Check the clinic details and click **Save details**.
2. Under **Messages and reminders** choose:
   - whether prescriptions and reminders are sent by email
   - whether the diagnosis is printed on prescriptions (off at first, because others may read the message; a change
     applies to new prescriptions)
   - how many days before the follow-up to remind the patient (2 at first), and at what time
   - the hours in which no reminders are sent
3. Click **Save settings**.

## Step 5: Add doctors and receptionists

*Clinic admin, page **Staff***

1. Click **Add person** and choose the **Role**.
2. Enter name, email and phone. A doctor's monthly report goes to this email address.
3. For a doctor, also enter the **Medical registration number** (required, printed on prescriptions), qualification,
   specialization and consultation fee.
4. Click **Suggest a password**, write it down, and click **Add**.
5. Give the person their email and password. They choose **Doctor** or **Receptionist** when they sign in, and need no
   authenticator app.

When someone leaves, click **Disable** next to their name. Their records stay.

**Doctors, before the first prescription:** click your name (bottom left; on a phone, the circle with your
initials at the top), and under **Signature** upload a photo of your signature on white paper, cropped to the signature. It is printed on new prescriptions.

## Step 6: Register a patient

*Receptionist or doctor, page **Patients***

1. The page lists all patients of the clinic. **Search first**, by name or full 10-digit mobile number, so that nobody
   is registered twice.
2. If the patient is not found, click **Register patient**.
3. Enter the mobile number and full name. Date of birth, sex and blood group are optional but useful in reports.
   Family members can share one number.
4. **Ask the patient** whether they want prescriptions and reminders by email, and tick the box only if they agree.
   Then enter their **Email**. Without both, nothing is sent.
5. Check the name and read the email address back, because prescriptions go there. Click **Register**.

The patient gets a number such as `CLN-000001`.

**To correct a mistake**, search for the patient and click **Correct details** (doctors: open the patient first). The
corrected name is also used on prescriptions whose medicine course is still running, and later messages go to the
corrected email address. Messages that were already sent are not repeated.

## Step 7: Doctor records a visit

*Doctor, page **Patients***

1. Find the patient in the list or with the search, and click the name.
2. If needed, click **Edit allergies and conditions** (also for the blood group). Allergies are shown in red.
3. Click **New visit** and fill in what you need:

   | Part | How |
   | --- | --- |
   | **Visit type** | New problem, Follow-up or Emergency |
   | **Complaint**, **Symptoms and findings** | Free text |
   | **BP, Pulse, Temp, Weight, SpO₂** | BP like `120/80`, temperature in °F |
   | **Diagnosis** | Type and pick from the list, or type your own and press Enter. The first one is the main one |
   | **Medicine** | Type and pick from the list, or type your own |
   | **Frequency** | Like `1-0-1` (morning, noon, night), or `SOS`, `OD`, `BD`, `TDS` |
   | **Days** | Required for every medicine; it decides when the reminder goes out |
   | **Advice for the patient** | Printed on the prescription |
   | **Private notes** | Only for the clinic's doctors; never printed or sent |
   | **Follow-up date** | Leave empty to use the end of the medicine course |

4. Click **Save visit**. If something is missing, the field is marked.

If the patient agreed, the prescription now goes to them by email, with the PDF attached. On the visit page you can also:

- **Open PDF** to print the prescription
- **Send again by email**
- **Edit visit**, for 24 hours and only by the doctor who recorded it. A changed prescription is sent again

Write in English letters: other scripts cannot be printed on the prescription yet.

## Step 8: Follow-up reminders

*Doctor or receptionist, page **Reminders***

Reminders are planned automatically when a visit is saved. If the patient comes back earlier, the old reminder is
cancelled.

- The email asks the patient to contact the clinic if the day does not suit them. Answers go to the clinic's email
  address, if one is entered under **Clinic**; the portal itself does not read them.
- A patient who wants no more emails tells the clinic: open the patient, **Turn off**.
- Doctors can use **Change time** and **Cancel reminder**. Receptionists can only look.
- The **Show** list also has sent, undelivered and cancelled reminders.

## Step 9: Reports

- **Doctor, page Reports:** visits, patients, fees, top diagnoses and medicines for each month, with **Download PDF**
  and **Download Excel**. A finished month is saved on the 1st; if a visit was edited later, click **Recalculate**.
- **Clinic admin, page Overview:** totals of the clinic and of each doctor for any period.
- **Clinic admin, page Messages:** messages that failed or were not sent, with the reason and **Send again**.

## Everyday help

| I want to | Do this |
| --- | --- |
| Change my password | Click your name, **Change password**. You are signed out everywhere |
| Sign in after forgetting my password | **Forgot password?** on the sign-in page. A code comes by email and is valid for 10 minutes |
| Sign in without my phone (admins) | Enter a recovery code instead of the 6 digits. Each works once |
| Move to a new phone (admins) | Click your name, enter a current or recovery code, **Set up again** |
| Help a clinic admin who lost phone and recovery codes | Super admin: **Clinics**, **Admin lost phone**. Call them first to be sure it is really them |
| Turn emails on or off for a patient | Doctor: open the patient, **Turn off** or **Patient agrees, turn on** |
| Use a shared computer | Always click **Sign out** when you leave. If you forget, the portal signs you out after 10 minutes without mouse, keyboard or touch |

## When something does not work

| What you see | What to do |
| --- | --- |
| "Email or password is wrong" | Check both. After 5 wrong tries, wait 15 minutes or use **Forgot password?** |
| "This is not the sign-in for your account" | Click **Choose another sign-in** and pick the role that the message names |
| "The code is wrong or was already used" | Wait for the next code. If it keeps failing, set the phone's time to automatic |
| "You were signed out after 10 minutes without activity" | Sign in again; the same page opens. A warning comes one minute before. A visit that was not saved is lost |
| "This account is disabled" | The clinic admin disabled the account, or the super admin suspended the clinic |
| A prescription was not sent | The patient has not agreed, has no email address, or messages are off in the clinic settings. The clinic admin sees the reason under **Messages** |
| The medicine or disease is not in the list | Type it yourself; the list is a small starter list |
| **Edit visit** is missing | More than 24 hours have passed, or another doctor recorded the visit |
| A key does nothing and red text appears | That character does not belong in the field, or the field is full. The red text says what is allowed |
| "Cannot reach the server" | Check the internet. On your own computer: is terminal 1 still running? |

## For developers

- [`backend/README.md`](backend/README.md): server, tests, how it is built
- [`frontend/README.md`](frontend/README.md): portal, tests
- [`deploy/README.md`](deploy/README.md): hosting on AWS Mumbai
- [Functional test cases](<docs/Clinic Portal - Functional Test Cases.md>)
- [Architecture document](<docs/Clinic Portal - Architecture (HLD and LLD).md>)
