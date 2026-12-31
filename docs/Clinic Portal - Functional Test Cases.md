# Clinic Portal: Functional Test Cases

These cases check that every feature does what it should, seen from the browser. Fill in the **Result** column while testing:
`Pass`, `Fail` (with a note or bug number) or `Skipped`.

| Tested by | Date | Version (`git rev-parse --short HEAD`) | Browser and device |
| --- | --- | --- | --- |
| Claude, with scripts that click through the portal | 25 Dec 2026 | `162282d` | Chrome 159 on a Mac |

The results below are from this run. Empty the **Result** column before the next one.

**Priority:** P1 = the clinic cannot work without it, or patient data is at risk. P2 = important. P3 = minor.

## Contents

1. [Before you start](#1-before-you-start)
2. [Sign-in and sign-out](#2-sign-in-and-sign-out-auth)
3. [Two-step sign-in of admins](#3-two-step-sign-in-of-admins-2fa)
4. [Forgotten and changed passwords](#4-forgotten-and-changed-passwords-pwd)
5. [Super admin: clinics](#5-super-admin-clinics-cln)
6. [Clinic admin: staff](#6-clinic-admin-staff-stf)
7. [Clinic admin: details and settings](#7-clinic-admin-details-and-settings-set)
8. [Doctor's account and signature](#8-doctors-account-and-signature-doc)
9. [Patients: search and registration](#9-patients-search-and-registration-pat)
10. [Patients: corrections, medical details, consent](#10-patients-corrections-medical-details-consent-pmd)
11. [Visits](#11-visits-vis)
12. [Prescription PDF](#12-prescription-pdf-pdf)
13. [Emails to patients](#13-emails-to-patients-eml)
14. [Follow-up reminders](#14-follow-up-reminders-rem)
15. [Messages page](#15-messages-page-msg)
16. [Doctor's monthly report](#16-doctors-monthly-report-rep)
17. [Clinic overview](#17-clinic-overview-ovr)
18. [Roles and separation of clinics](#18-roles-and-separation-of-clinics-sec)
19. [Field rules](#19-field-rules-fld)
20. [Screens, devices and connection problems](#20-screens-devices-and-connection-problems-ui)
21. [One complete run](#21-one-complete-run-e2e)
22. [Not covered](#22-not-covered)

## 1. Before you start

Start the portal as described in the [README](../README.md#start-the-portal-on-your-computer). Portal: http://localhost:5173. Emails arrive in the test inbox at
http://localhost:8025. **Use made-up patients only**, and do not run these tests in a clinic's real portal.

Create this test data once. Section 21 can be used to do it.

| Name in the cases | What it is |
| --- | --- |
| **Super admin** | `admin@medconnect.local`; password in the README |
| **Clinic A**, **Clinic B** | Two clinics made by the super admin |
| **Admin A**, **Admin B** | The clinic admin of each, with an authenticator app |
| **Doctor A1**, **Doctor A2**, **Doctor B** | Two doctors in clinic A, one in clinic B |
| **Reception A** | A receptionist in clinic A |
| **Patient R** | Ravi Kumar, `9876543210`, agreed to emails, `ravi@example.com`, registered in clinic A |
| **Patient N** | Sita Devi, `9876543211`, did not agree, no email, registered in clinic A |

A new clinic starts with these settings: emails on, diagnosis not printed, reminder 2 days before at 10 am, no reminders from 8 pm to 9 am.

## 2. Sign-in and sign-out (AUTH)

**Before:** Signed out. Doctor A1 exists. Choose the role of the person before each sign-in.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| AUTH-01 | P1 | Sign in with the right password | Enter Doctor A1's email and password, **Sign in** | **Patients** opens. The menu shows Patients, Reminders, Reports, and the doctor's name | Pass |
| AUTH-02 | P1 | Wrong password | Enter the right email and a wrong password | "Email or password is wrong". Nobody is signed in | Pass |
| AUTH-03 | P1 | Unknown email | Enter an email that has no account | The same message as for a wrong password, so nobody can find out who has an account | Pass |
| AUTH-04 | P2 | Empty fields | Leave email or password empty, **Sign in** | The browser asks for the missing field | Pass |
| AUTH-05 | P2 | Email in capital letters | Enter the email in capitals with the right password | Signed in | Pass |
| AUTH-06 | P1 | Too many wrong passwords | Enter a wrong password 5 times, then the right one | "Too many failed logins; try again later", also for the right password. It works again after 15 minutes | Pass |
| AUTH-07 | P1 | Disabled person | Admin A disables Reception A. Reception A signs in | "This account is disabled" | Pass |
| AUTH-08 | P1 | First page of each role | Sign in as each of the four roles | Super admin: Clinics. Clinic admin: Overview. Doctor and receptionist: Patients | Pass |
| AUTH-09 | P1 | Sign out | Click **Sign out**, then the browser's Back button | The sign-in page stays; no patient data is shown | Pass |
| AUTH-10 | P2 | Reload keeps the session | Sign in and reload the page | Still signed in, on the same page | Pass |
| AUTH-11 | P2 | Two tabs | Open the portal in two tabs and sign out in one | The other tab is signed out too | Pass |
| AUTH-12 | P2 | Same person signs in again | As Doctor A1 open **Reminders**, sign out, sign in as Doctor A1 | **Reminders** opens again | Pass |
| AUTH-13 | P1 | Another person signs in on the same computer | As Doctor A1 open a patient, sign out, sign in as Reception A | **Patients** opens, not the page the doctor had open | Pass |
| AUTH-14 | P2 | Long session | Keep using the portal for more than 16 minutes, then open a patient | It opens without a new sign-in | Pass |
| AUTH-15 | P1 | No activity | Sign in and leave mouse, keyboard and touch alone for 10 minutes | After 9 minutes a warning counts down. After 10 minutes all tabs show the sign-in page with the reason. Signing in opens the same page again | Pass (automated) |
| AUTH-16 | P2 | Stay signed in | When the warning appears, click **Stay signed in** or press a key | The warning goes away and the 10 minutes start again | Pass (automated) |
| AUTH-17 | P1 | Browser closed | Sign in, close the browser, and open the portal after more than 10 minutes | The sign-in page opens | Pass (automated) |
| AUTH-18 | P1 | Own sign-in for each role | Open the portal in a new browser, choose each role in turn and sign in with an account of that role | The page names the role. The sign-in works | Pass (automated) |
| AUTH-19 | P1 | Sign-in of another role | Choose **Receptionist** and enter Doctor A1's email and right password | Refused; the message names the right sign-in. With a wrong password it says only "Email or password is wrong" | Pass (automated) |
| AUTH-20 | P2 | Remembered role | Sign in as Reception A, sign out, and open the portal again | The receptionist sign-in opens. **Choose another sign-in** shows all four roles | Pass (automated) |

## 3. Two-step sign-in of admins (2FA)

**Before:** An authenticator app on a phone. An admin who has not signed in yet.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| 2FA-01 | P1 | First sign-in | Sign in as a new clinic admin | **Set up two-step sign-in** appears with a square code to scan. The portal is not open yet | Pass |
| 2FA-02 | P1 | Finish the setup | Scan the code, enter the 6 digits, **Continue** | Ten recovery codes are shown | Pass |
| 2FA-03 | P2 | Recovery codes must be confirmed | Click **Open the portal** without the tick | The page stays until **I have saved these codes** is ticked | Pass |
| 2FA-04 | P1 | Next sign-in | Sign out and in again | Email and password are followed by **Enter your code**. The current 6 digits open the portal | Pass |
| 2FA-05 | P1 | Wrong code | Enter `000000` | "The code is wrong or was already used; wait for the next one" | Pass |
| 2FA-06 | P1 | Same code twice | Sign in with a code, sign out, use the same code at once | Refused. The next code works | Pass |
| 2FA-07 | P1 | Recovery code | Enter a recovery code instead of the 6 digits | Signed in. The account page shows one code less | Pass |
| 2FA-08 | P1 | Recovery code twice | Use the same recovery code again | Refused | Pass |
| 2FA-09 | P1 | Too many wrong codes | Enter 5 wrong codes, then a right one, also after starting the sign-in again | "Too many wrong codes; try again later" | Pass |
| 2FA-10 | P2 | Waiting too long | Enter the password, wait more than 10 minutes, enter the code | The sign-in page returns: "This took too long; sign in again" | Pass |
| 2FA-11 | P2 | New phone | Click your name, enter a current or recovery code, **Set up again** | Signed out on all devices. The next sign-in shows a new square code; codes of the old setup no longer work | Pass |
| 2FA-12 | P1 | Lost phone and recovery codes | Super admin: **Clinics**, **Admin lost phone**, enter Admin A's email, **Reset two-step sign-in** | "Done. … sets up a new phone at the next sign-in." Admin A then gets a new square code | Pass |
| 2FA-13 | P1 | Reset for a wrong email | Same as before, with a doctor's email or that of Admin B | Refused; nothing is reset | Pass |
| 2FA-14 | P2 | Doctors and receptionists | Sign in as Doctor A1 and Reception A | No code is asked | Pass |

## 4. Forgotten and changed passwords (PWD)

**Before:** The test inbox is open.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| PWD-01 | P1 | Reset by email | **Forgot password?**, enter Doctor A1's email, **Email me a code**. Enter the 8 digits from the email and a new password twice | The password is changed. The new one works, the old one does not | Pass |
| PWD-02 | P1 | Unknown email | Ask for a code for an email without an account | The same page as for a real account; no email is sent | Pass |
| PWD-03 | P1 | Wrong code | Enter 8 other digits | "The code is wrong or has expired" | Pass |
| PWD-04 | P1 | Too many wrong codes | Enter 5 wrong codes, then the right one | "Too many attempts; try again later", also for the right code. It works again after 10 minutes, with a new code | Pass |
| PWD-05 | P2 | Code after 10 minutes | Use the code after more than 10 minutes | "The code is wrong or has expired" | Pass |
| PWD-06 | P2 | Code twice | Use a code that already changed the password | Refused | Pass |
| PWD-07 | P2 | Reset after a blocked sign-in | Enter 5 wrong passwords, then reset by email | The new password works at once, without waiting 15 minutes | Pass |
| PWD-08 | P1 | Change the password | Click your name, enter the current and the new password twice, **Change password** | Signed out on all devices. Only the new password works | Pass |
| PWD-09 | P1 | Wrong current password | Change the password with a wrong current one | "Current password is wrong" | Pass |
| PWD-10 | P2 | Two different new passwords | Enter different texts in the two fields | "The two new passwords differ"; it cannot be saved | Pass |
| PWD-11 | P2 | Short password | Enter 9 characters | "At least 10 characters" | Pass |
| PWD-12 | P3 | Many requests | Ask for a code 4 times within 10 minutes | The page looks the same each time, but only 3 emails arrive | Pass |

## 5. Super admin: clinics (CLN)

**Before:** Signed in as super admin.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| CLN-01 | P1 | Add a clinic | **Add clinic**, enter clinic name, admin name, admin email, **Suggest a password**, **Add clinic** | "… is ready. Its admin can sign in as …". The clinic is in the list as **Active** | Pass |
| CLN-02 | P1 | New admin can sign in | Sign in with the email and password from CLN-01 | The setup of two-step sign-in starts | Pass |
| CLN-03 | P1 | Required fields | Leave clinic name, admin name, admin email or password empty | It cannot be saved; the missing field is marked | Pass |
| CLN-04 | P1 | Email already used | Add a clinic with an admin email that exists, also in another clinic | "This email is already registered". No clinic is added | Pass |
| CLN-05 | P2 | Cancel | Fill in the form and click **Cancel** | The list returns; nothing was added | Pass |
| CLN-06 | P1 | Suspend a clinic | **Suspend**, **Yes, suspend** | **Suspended** is shown. Nobody of that clinic can sign in; those signed in lose access within 16 minutes. Other clinics are not affected | Pass |
| CLN-07 | P1 | Activate a clinic | **Activate**, **Yes, activate** | Its people can sign in again and all data is still there | Pass |
| CLN-08 | P1 | No medical data | Look through the menu and open `/`, `/reports`, `/reminders` | Only **Clinics** is available; no patients anywhere | Pass |

## 6. Clinic admin: staff (STF)

**Before:** Signed in as Admin A, page **Staff**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| STF-01 | P1 | Add a doctor | **Add person**, Role Doctor, name, email, registration number, password, **Add** | "… can now sign in as …". The doctor can sign in without a code | Pass |
| STF-02 | P1 | Doctor without registration number | Leave **Medical registration number** empty | It cannot be saved | Pass |
| STF-03 | P1 | Add a receptionist | Role Receptionist | No doctor fields are asked. The person can sign in | Pass |
| STF-04 | P2 | Add another clinic admin | Role Clinic admin | The person sets up two-step sign-in and then sees the clinic admin's pages | Pass |
| STF-05 | P1 | Email already used | Use the email of another person, also of clinic B | "This email is already registered" | Pass |
| STF-06 | P1 | Disable a person | **Disable**, **Yes, disable** | **Disabled** is shown. The person cannot sign in; a person signed in loses access within 16 minutes. Their visits stay | Pass |
| STF-07 | P2 | Enable again | **Enable** and confirm | The person can sign in again | Pass |
| STF-08 | P2 | Not yourself | Look at your own row, marked (you) | No **Disable** button | Pass |
| STF-09 | P2 | Suggested password | Click **Suggest a password** twice | Two different passwords that are accepted | Pass |
| STF-10 | P1 | Only this clinic | Compare the list with clinic B's people | Nobody of clinic B is listed | Pass |

## 7. Clinic admin: details and settings (SET)

**Before:** Signed in as Admin A, page **Clinic**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| SET-01 | P1 | Save clinic details | Change phone and address, **Save details**, reload | "Clinic details saved." The values are still there | Pass |
| SET-02 | P1 | Details on the prescription | After SET-01 record a new visit with a medicine | The PDF shows the new name, address and phone | Pass |
| SET-03 | P2 | Landline | Enter `(020) 2553-1234` | Accepted and stored as a landline number | Pass |
| SET-04 | P1 | Turn messages off | Untick **Send prescriptions and reminders by email**, save, record a visit for Patient R | No email. The visit page says it was not sent; **Messages** says "Turned off in the clinic settings" | Pass |
| SET-05 | P1 | Diagnosis off (default) | Leave **Print the diagnosis on prescriptions** unticked, record a visit with a diagnosis | The PDF has no diagnosis; the visit page still shows it | Pass |
| SET-06 | P1 | Diagnosis on | Tick it, save, record a **new** visit with a diagnosis | The PDF shows the diagnosis. The text of the email does not | Pass |
| SET-07 | P2 | Reminder days and hour | Set 3 days before and 11 am, save, record a visit with a course of 20 days | The visit page shows the reminder 3 days before the last day of the course, at 11:00 am | Pass |
| SET-08 | P2 | Existing reminders stay | After SET-07 look at a reminder planned earlier | Its time has not changed | Pass |
| SET-09 | P2 | Quiet hours | Set **Send reminders at** to an hour inside the quiet hours and record a visit | The reminder is planned for the end of the quiet hours | Pass |
| SET-10 | P2 | No quiet time | Choose the same hour in both fields | Reminders are planned exactly for **Send reminders at** | Pass |
| SET-11 | P2 | Short course, late reminder on | Tick **For short courses …**, record a visit with a course of 1 day | A reminder is planned for the next day | Pass |
| SET-12 | P2 | Short course, late reminder off | Untick it, record a visit with a course of 1 day | No reminder is planned | Pass |
| SET-13 | P2 | Days out of range | Enter 31 days before | "Must be 0 to 30" | Pass |

## 8. Doctor's account and signature (DOC)

**Before:** Signed in as Doctor A1. Click the name at the bottom left; on a phone, the circle with the initials.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| DOC-01 | P2 | Save doctor details | Change qualification and fee, **Save details** | "Doctor details saved." New prescriptions show the qualification | Pass |
| DOC-02 | P2 | Fee in reports | Set the fee to 500 and record one visit | The monthly report and the clinic's overview rise by ₹500. Earlier visits keep their fee | Pass |
| DOC-03 | P1 | Upload a signature | Choose a PNG or JPEG image | "Signature saved." It is printed on new prescriptions | Pass |
| DOC-04 | P2 | Not an image | Choose a PDF or a text file renamed to `.png` | "This file cannot be read. Choose a PNG or JPEG image." The old signature stays | Pass |
| DOC-05 | P3 | Replace a signature | Upload another image | New prescriptions have the new one; earlier PDFs do not change | Pass |

## 9. Patients: search and registration (PAT)

**Before:** Signed in as Reception A, page **Patients**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| PAT-01 | P1 | Search by name | Type `ravi` | Patient R is found; capitals do not matter | Pass |
| PAT-02 | P1 | Search by phone | Type `98765 43210`, then `+91 9876543210` | Patient R is found both times | Pass |
| PAT-03 | P2 | Incomplete number | Type `98765` | "Enter the full 10-digit mobile number"; no list | Pass |
| PAT-04 | P2 | Nobody found | Type a name that does not exist | "No patient of this clinic matches …" | Pass |
| PAT-05 | P3 | The search is taken over | Search for a new number, **Register patient** | The number is already filled in | Pass (after a fix: a quick click took over the previous search) |
| PAT-06 | P1 | Register a patient | Enter number and name, no tick, **Register** | "… is registered as CLN-…". Numbers count up in each clinic | Pass |
| PAT-07 | P1 | Register with consent | Tick the consent box and enter an email | Registered; the doctor's patient page says "Emails are on: the patient agreed." | Pass |
| PAT-08 | P1 | Consent without an email | Tick the box, leave **Email** empty, **Register** | "Enter the email address, or remove the tick below". Nothing is saved | Pass |
| PAT-09 | P2 | Email without consent | Enter an email, no tick | Registered. No emails are sent | Pass |
| PAT-10 | P1 | Same person twice | Register Patient R again with the same number and name | Still one patient with the same CLN number | Pass |
| PAT-11 | P1 | Family with one number | Register another name with Patient R's number | Two patients; a search by the number shows both | Pass |
| PAT-12 | P1 | Double click on Register | Click **Register** twice quickly | One patient | Pass |
| PAT-13 | P2 | Newborn and old patient | Dates of birth: today, and 95 years ago | Both accepted; the age is right in the list | Pass |
| PAT-14 | P3 | Very long name | Enter a name of 70 characters | Fits in the list, on the visit page and in the PDF | Pass |
| PAT-15 | P3 | Name with signs | Enter `Arjun O'Brien-D'Souza` | Accepted and shown the same everywhere | Pass |
| PAT-16 | P2 | A doctor registers | As Doctor A1 register a patient | The patient's page opens directly | Pass |
| PAT-17 | P1 | All patients | Open **Patients** without typing anything | All patients of the clinic by name, 20 on a page, with their number. No patient of another clinic | Pass (automated) |

## 10. Patients: corrections, medical details, consent (PMD)

**Before:** Patient R has a visit whose medicine course is still running.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| PMD-01 | P1 | Correct a name | As Reception A search, **Correct details**, change the name, **Save details** | The new name is shown everywhere, also in the PDF of the running course | Pass |
| PMD-02 | P1 | Correct an email | Change the email, then as Doctor A1 **Send again by email** | The email goes to the new address only. Earlier emails are not repeated by themselves | Pass |
| PMD-03 | P2 | Name that already exists | Change name and number to those of another patient | Refused: "… already has this name and number" | Pass |
| PMD-04 | P2 | Remove an email | Empty the email of a patient who agreed | The patient page says "No email address is recorded." with **Add it** | Pass |
| PMD-05 | P1 | Allergies | As Doctor A1 open the patient, **Edit allergies and conditions**, enter `Penicillin`, **Save** | Shown in red on the patient page and while writing a visit | Pass |
| PMD-06 | P1 | Turn emails off | As Doctor A1 **Turn off**, then record a visit | "Emails are off". No email is sent | Pass |
| PMD-07 | P1 | Turn emails on | **Patient agrees, turn on**, then **Send again by email** on a visit | The email arrives | Pass |
| PMD-08 | P1 | Agreed, but no address | For Patient N click **Patient agrees, turn on** | "No email address is recorded." **Add it** opens the correction page | Pass |
| PMD-09 | P2 | History | Open a patient with several visits | All visits of this clinic, newest first; each opens | Pass |

## 11. Visits (VIS)

**Before:** Signed in as Doctor A1, a patient is open, **New visit**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| VIS-01 | P1 | Complete visit | Enter complaint, vitals, a diagnosis and a medicine with dose, frequency and days, **Save visit** | "Visit saved." All values are shown, with the reminder's time | Pass |
| VIS-02 | P1 | Only a complaint | Enter only a complaint | Saved. No prescription, no email, no reminder | Pass |
| VIS-03 | P1 | Empty visit | Click **Save visit** at once | "Add a complaint, a diagnosis or a medicine" | Pass |
| VIS-04 | P1 | Diagnosis from the list | Type `deng`, pick **Dengue fever** | Added. The first of several diagnoses is marked **main** | Pass |
| VIS-05 | P2 | Own diagnosis | Type `Dehydration`, press Enter | Added; × removes it | Pass |
| VIS-06 | P1 | Medicine from the list | Type `dolo`, pick **Dolo 650** with the mouse, then once with arrow keys and Enter | The name and strength are filled in | Pass |
| VIS-07 | P2 | Own medicine | Type a name that is not in the list and leave the field | Accepted and printed as typed | Pass |
| VIS-08 | P1 | Half-filled medicine | Enter a medicine without frequency or days, **Save visit** | Not saved; the missing fields are marked and the first one gets the cursor | Pass |
| VIS-09 | P2 | Several medicines | **Add medicine** four times, remove the second | The right one is removed. The course ends with the longest medicine | Pass |
| VIS-10 | P1 | End of the course | Medicine for 20 days, saved today | The course ends 19 days after today, because today is day 1 | Pass |
| VIS-11 | P1 | Follow-up date | Enter a follow-up date | The reminder follows this date, not the end of the course | Pass |
| VIS-12 | P2 | Follow-up without a medicine | Only a complaint and a follow-up date | A reminder is planned | Pass |
| VIS-13 | P2 | Follow-up in the past | Enter yesterday; then a day more than two years ahead | "Cannot be in the past"; "Must be within two years" | Pass |
| VIS-14 | P1 | Private notes | Write something in **Private notes** | Doctors of the clinic see it on the visit; it is not in the PDF or email | Pass |
| VIS-15 | P1 | Double click on Save | Click **Save visit** twice quickly | One visit, one email | Pass |
| VIS-16 | P1 | Leave without saving | Write a complaint, click **Patients** or the browser's Back button | "Leave without saving?" **Keep writing** keeps the text, **Leave** drops it | Pass |
| VIS-17 | P1 | Connection lost while saving | Turn off the internet or stop the backend, **Save visit**, then connect again and save | "Cannot reach the server"; the text stays. The second try saves the visit | Pass |
| VIS-18 | P1 | Edit a visit | **Edit visit** within 24 hours, change the days, **Save changes** | The heading is "Prescription (revised)". The patient gets the changed prescription | Pass |
| VIS-19 | P2 | Edit without changing medicines | Change only the complaint | Saved. The prescription is not marked as revised and not sent again | Pass |
| VIS-20 | P1 | Edit after 24 hours | Open a visit from more than 24 hours ago | No **Edit visit** button | Pass (visit made 25 hours old in the database) |
| VIS-21 | P1 | Edit another doctor's visit | As Doctor A2 open a visit of Doctor A1 | It can be read; there is no **Edit visit** button | Pass |

## 12. Prescription PDF (PDF)

**Before:** A visit with a medicine exists, page of the visit.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| PDF-01 | P1 | Open the PDF | **Open PDF** | It opens in a new tab and can be printed | Pass |
| PDF-02 | P1 | Contents | Compare the PDF with the visit | Right: clinic, doctor, registration number, patient, age, sex, date, vitals, complaint, every medicine with dose, frequency, time, days, and the end of the course | Pass |
| PDF-03 | P1 | Advice and follow-up | Enter advice and a follow-up date | Both are printed | Pass |
| PDF-04 | P1 | Signature | Doctor with a signature | The signature is printed | Pass |
| PDF-05 | P2 | Many medicines | Prescribe 30 medicines | All are printed; further pages are used and numbered | Pass |
| PDF-06 | P1 | Revised prescription | Edit the medicines, open the PDF | It shows the new medicines and is marked as revised | Pass |
| PDF-07 | P2 | Age of small children | Patients of 5 days, 8 months and 6 years | The age is in days, months and years | Pass |
| PDF-08 | P1 | Link expires | Copy the address of the PDF and open it after more than 15 minutes | Access is refused | Pass |

## 13. Emails to patients (EML)

**Before:** Clinic A sends emails. The test inbox is open.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| EML-01 | P1 | Prescription arrives | Record a visit with a medicine for Patient R | One email to the right address within a minute, with `Prescription.pdf` attached | Pass |
| EML-02 | P1 | Contents | Read the email | Right: patient's name, doctor, date, last day of the course, clinic's name and phone, and how to stop the emails | Pass |
| EML-03 | P1 | No diagnosis in the text | Record a visit with a diagnosis | The email text does not name it, whatever the setting is | Pass |
| EML-04 | P1 | No consent | Record a visit with a medicine for Patient N | No email. The visit page says why, and to print the PDF instead | Pass |
| EML-05 | P2 | Sender and answers | Enter a clinic email under **Clinic**, then send a prescription | The clinic's name is the sender; an answer goes to the clinic's email | Pass |
| EML-06 | P1 | Changed prescription | Edit the medicines of a visit | A second email says that the prescription has changed and has the new PDF | Pass |
| EML-07 | P1 | Send again | **Send again by email** | "The prescription is being sent again." One more email | Pass |
| EML-08 | P2 | Double click on Send again | Click it twice quickly | One more email, not two | Pass |
| EML-09 | P1 | Send again after fixing the reason | Patient agreed but without an address: **Send again** (refused), add the email, **Send again** within a minute | The second try is sent | Pass |
| EML-10 | P2 | Family with one address | Record a visit for two patients with the same email | Two emails, each with the right name and PDF | Pass |

## 14. Follow-up reminders (REM)

**Before:** Patient R has a visit with a course of 20 days. Page **Reminders**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| REM-01 | P1 | Planned automatically | Open **Reminders** after the visit | The patient is under **Upcoming** with the right time and follow-up date | Pass |
| REM-02 | P1 | Change the time | As Doctor A1 **Change time**, choose 2 minutes from now, outside the quiet hours, **Save time** | The reminder email arrives within about a minute after that time. The entry moves to **Sent** | Pass |
| REM-03 | P1 | Contents | Read the reminder email | Right: patient, doctor, clinic and date. It asks to contact the clinic if the day does not suit, and does not say "Reply 1" | Pass |
| REM-04 | P1 | Cancel | **Cancel reminder**, **Yes, cancel it** | It moves to **Cancelled**: "Cancelled by the doctor". No email is sent | Pass |
| REM-05 | P2 | Keep it | **Cancel reminder**, **Keep it** | Nothing changes | Pass |
| REM-06 | P2 | Time in the past | Choose a time that has passed | "Choose a time in the future" | Pass |
| REM-07 | P1 | Patient returns earlier | Record a new visit for the same patient with the same doctor | The old reminder is cancelled: "The patient came back earlier" | Pass |
| REM-08 | P1 | Visit edited | Change the days of the medicine | The old reminder is cancelled: "Replaced after the visit was edited". A new one has the new date | Pass |
| REM-09 | P1 | Consent withdrawn | Turn emails off for the patient, let the reminder become due | No email. Under **Not delivered**: "the patient has not agreed to messages" | Pass |
| REM-10 | P1 | Quiet hours | Move a reminder to a time inside the quiet hours | It is sent when the quiet hours end | Pass (sent at 12:00) |
| REM-11 | P2 | Filter | Use **Show**, **From** and **To** | Only matching reminders. **To** before **From**: "Must not be before From" | Pass |
| REM-12 | P1 | Receptionist | Open the page as Reception A | The list is visible, without **Change time** and **Cancel reminder** | Pass |
| REM-13 | P2 | Send another | For a sent reminder **Send another** with a new time | A second reminder is sent at that time | Pass |

## 15. Messages page (MSG)

**Before:** Signed in as Admin A, page **Messages**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| MSG-01 | P1 | Not sent messages | Choose **Not sent** | The message to Patient N is listed: "The patient has not agreed to these messages" | Pass |
| MSG-02 | P1 | Missing address | Look at the message of a patient who agreed but has no email | "No email address is recorded for the patient" | Pass |
| MSG-03 | P1 | Send again | Fix the reason, then **Send again** | The email arrives; the message moves to **Sent** | Pass |
| MSG-04 | P2 | Send again without fixing | **Send again** at once | "Still not sent." with the reason | Pass |
| MSG-05 | P1 | Privacy | Look at messages to patients | The email is hidden except for the first letter and what follows the @. No text, no diagnosis | Pass |
| MSG-06 | P2 | Failed delivery | Stop the mail server (`docker compose stop mailpit` in `backend`), send a prescription, wait about 40 minutes | After the first try and three more, the message is under **Failed** with a reason. After starting it again, **Send again** works | Pass (with shorter waits between the tries) |
| MSG-07 | P2 | Mail server back in time | As before, but start the mail server again after 2 minutes | The email is sent by itself | Pass |

## 16. Doctor's monthly report (REP)

**Before:** Signed in as Doctor A1, page **Reports**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| REP-01 | P1 | This month | Record some visits and compare | Visits, patients, new and returning, fees, diagnoses and medicines are right | Pass |
| REP-02 | P1 | Own visits only | Doctor A2 records a visit | Doctor A1's numbers do not change | Pass |
| REP-03 | P2 | Other months | Use the arrows and the list | The right month. No month in the future | Pass |
| REP-04 | P2 | Empty month | Choose a month without visits | "No visits in this month." No downloads | Pass |
| REP-05 | P1 | Download PDF | **Download PDF** | `report-<month>.pdf` with the numbers of the screen | Pass |
| REP-06 | P1 | Download Excel | **Download Excel** | `report-<month>.xlsx` opens and has the same numbers | Pass |
| REP-07 | P2 | Recalculate | Choose a finished month, **Recalculate** | "The report is up to date." The button does not exist for this month | Pass |
| REP-08 | P2 | Report by email | Be running on the 1st of a month at 6 am | Each doctor with visits in the last month gets it by email | Pass (started by hand, not on the 1st) |

## 17. Clinic overview (OVR)

**Before:** Signed in as Admin A, page **Overview**.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| OVR-01 | P1 | Totals | Compare with the visits of all doctors of clinic A | Visits, patients and fees are right, in total and for each doctor | Pass |
| OVR-02 | P1 | Period | Change **From** and **To** | Only visits of these days, both included | Pass |
| OVR-03 | P2 | Wrong period | **To** before **From**; then more than one year | "Must not be before From"; "Give a period of at most one year" | Pass |
| OVR-04 | P2 | New clinic | Open it in a clinic without visits | "No visits in this period." with a link to add doctors | Pass |
| OVR-05 | P2 | Messages to patients | Compare with the page **Messages** | Sent, failed and not sent are right. No "Delivered", which exists only for WhatsApp | Pass |

## 18. Roles and separation of clinics (SEC)

**Before:** People of both clinics.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| SEC-01 | P1 | Receptionist sees no medical data | As Reception A use every page | No visits, diagnoses, allergies, medicines or reports | Pass |
| SEC-02 | P1 | Receptionist opens medical addresses | Copy the address of a patient and of a visit from Doctor A1, open them as Reception A; also `/reports` | The **Patients** page opens instead | Pass |
| SEC-03 | P1 | Clinic admin sees no patients | As Admin A open the address of a patient | The **Overview** opens instead | Pass |
| SEC-04 | P1 | Doctor cannot open admin pages | As Doctor A1 open `/staff`, `/clinic`, `/messages`, `/clinics` | The **Patients** page opens instead | Pass |
| SEC-05 | P1 | Other clinic: search | As Doctor B search for Patient R by number and name | Nobody is found | Pass |
| SEC-06 | P1 | Other clinic: address | As Doctor B open the address of Patient R and of one of the visits | An error; no data of clinic A | Pass |
| SEC-07 | P1 | Same person in two clinics | Register Patient R in clinic B as well, record a visit there | Each clinic sees only its own visits. A correction or consent in one does not change the other | Pass |
| SEC-08 | P1 | Not signed in | Open the address of a patient without signing in | The sign-in page | Pass |
| SEC-09 | P2 | Scripts as text | Enter `<script>alert(1)</script>` as a complaint and as private notes, save | It is shown as text; no window opens | Pass |

## 19. Field rules (FLD)

The rules are checked while typing and again when saving. A refused key changes nothing and shows the reason.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| FLD-01 | P1 | Mobile: more than 10 digits | Type `98765432101` | Stays `9876543210`: "A mobile number has only 10 digits" | Pass |
| FLD-02 | P1 | Mobile: first digit | Type `5` | "A mobile number starts with 6, 7, 8 or 9" | Pass |
| FLD-03 | P1 | Mobile: letters | Type `98a` | `a` is not taken: "Only digits" | Pass |
| FLD-04 | P1 | Mobile: too short | Type 9 digits and leave the field | "Enter a 10-digit mobile number" | Pass |
| FLD-05 | P2 | Mobile: pasted | Paste `+91 98765-43210` | Becomes `9876543210` | Pass |
| FLD-06 | P2 | Clinic phone | Leave the field with 8 digits | "Enter 10 digits; a landline needs its area code" | Pass |
| FLD-07 | P1 | Name | Type `Ravi2`; then only `R` and leave | `2` is not taken; "Enter the full name" | Pass |
| FLD-08 | P1 | Email | Enter `ravi@test`; then `a@b@c.in` | "Enter an email address like name@example.com"; "An email address has only one @" | Pass |
| FLD-09 | P3 | Email with a space | Type `ra vi@example.com` | The space is dropped | Pass |
| FLD-10 | P1 | Date of birth | Choose tomorrow; then a year 130 years ago | "Cannot be in the future"; "Check the year" | Pass |
| FLD-11 | P2 | PIN code | Type `0`; type 7 digits; leave with 5 | "A PIN code does not start with 0"; only 6 are taken; "Enter all 6 digits" | Pass |
| FLD-12 | P2 | Registration number | Enter `ABC` | "A registration number contains digits" | Pass |
| FLD-13 | P1 | Blood pressure | Enter `120`, `80/120`, `301/80` | "Write it like 120/80"; the first number must be larger; at most 300. `120/80` is accepted | Pass |
| FLD-14 | P1 | Pulse 20 to 300 | Enter 19, 20, 300, 301 | 19 and 301 are refused | Pass |
| FLD-15 | P1 | Temperature 80 to 115 °F | Enter 79, 98.6, 116; then type 98.65 | 79 and 116 are refused, 98.6 is accepted. The 5 is not taken: one decimal at most | Pass |
| FLD-16 | P1 | Weight 0.3 to 400 kg | Enter 0.2, 0.3, 400, 401 | 0.2 and 401 are refused | Pass |
| FLD-17 | P1 | SpO₂ 30 to 100 | Enter 29, 30, 100, 101 | 29 and 101 are refused | Pass |
| FLD-18 | P1 | Days 1 to 365 | Enter 0, 1, 365, 366; then type a point | 0 and 366 are refused; the point is not taken | Pass |
| FLD-19 | P2 | Quantity 1 to 10,000 | Enter 0, 1, 10000, 10001 | 0 and 10001 are refused | Pass |
| FLD-20 | P1 | Frequency | Enter `1-0-1`, `sos`, `BD`, `often` | `often` is refused: "Like 1-0-1 or SOS". `sos` becomes `SOS` | Pass |
| FLD-21 | P2 | Fee 0 to 1,00,000 | Enter 100001; then type 500.555 | 100001 is refused. The last 5 is not taken: two decimals at most | Pass |
| FLD-22 | P1 | Other scripts | Enter `खांसी` as a complaint or medicine | "Use English letters; other scripts cannot be printed on the prescription yet". It cannot be saved | Pass |
| FLD-23 | P3 | Other scripts in private notes | Enter `खांसी` in **Private notes** | Accepted, because notes are never printed | Pass |

## 20. Screens, devices and connection problems (UI)

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| UI-01 | P1 | Phone | Use the main pages at a width of about 390 px | Menu at the bottom; nothing is cut off and no sideways scrolling | Pass (size of a phone in Chrome, not a real phone) |
| UI-02 | P2 | Tablet and large screen | 768 px and 1920 px | Everything is readable and reachable | Pass (sizes set in Chrome) |
| UI-03 | P2 | Browsers | AUTH-01, PAT-07, VIS-01 and PDF-01 in Chrome, Safari, Firefox and Edge | The same result everywhere | Skipped: only Chrome tested |
| UI-04 | P2 | Keyboard only | Sign in, register a patient and save a visit without a mouse | Everything can be reached; it is visible where you are | Pass |
| UI-05 | P2 | Server not reachable | Stop the backend and reload the portal | "Cannot reach the server. Check your internet connection." **Try again** works once it runs again | Pass |
| UI-06 | P3 | Unknown address | Open `/does-not-exist` | The first page of your role opens | Pass |
| UI-07 | P3 | Long lists | More than 20 people, clinics or messages | Pages can be turned; no entry is missing or shown twice | Pass |

## 21. One complete run (E2E)

The shortest check after every new version. Do the steps in this order; each needs the one before.

| ID | Priority | Test case | Steps | Expected result | Result |
| --- | --- | --- | --- | --- | --- |
| E2E-01 | P1 | Clinic | Super admin adds a clinic | Its admin can sign in and set up two-step sign-in | Pass |
| E2E-02 | P1 | Staff | The admin saves the clinic details and adds a doctor and a receptionist | Both can sign in | Pass |
| E2E-03 | P1 | Patient | The receptionist registers a patient with email and consent | The patient has a CLN number | Pass |
| E2E-04 | P1 | Visit | The doctor finds the patient and saves a visit with a diagnosis and a medicine | The visit is saved and a reminder is planned | Pass |
| E2E-05 | P1 | Email | Look at the inbox | The prescription has arrived with the right PDF | Pass |
| E2E-06 | P1 | Change | The doctor edits the medicine within 24 hours | A changed prescription arrives; the reminder has moved | Pass |
| E2E-07 | P1 | Reminder | The doctor moves the reminder to 2 minutes from now | The reminder arrives | Pass |
| E2E-08 | P1 | Numbers | Open the doctor's report and the admin's overview | Both count this visit and these messages | Pass |
| E2E-09 | P1 | End of access | The admin disables the receptionist | The receptionist cannot sign in | Pass |

## 22. Not covered

- **WhatsApp:** postponed. Test sending, delivery states and the patient's answers `1`, `2` and `STOP` when a clinic is switched over.
- **Real email providers:** the test inbox accepts everything. Before real use, check with a real mailbox that emails arrive and are not marked as spam.
- **SMS, Hindi texts and limits of a plan:** not built yet.
- **Speed under load, backup and recovery, security testing:** these are not functional tests.
