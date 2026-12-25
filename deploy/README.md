# Clinic Portal on AWS Mumbai

One ARM server runs the portal, the backend, Redis and RabbitMQ with Docker Compose; the database is RDS PostgreSQL and
files are in S3. This is the document's setup for the first 20 to 50 clinics, with the database moved to RDS so that
AWS takes care of its encryption and backups.

| Part | Protection |
| --- | --- |
| Web | HTTPS certificate obtained and renewed automatically (Let's Encrypt), 30 sign-in calls a minute per address |
| Server | Only ports 80 and 443 are open; shell access through Session Manager, no SSH |
| Database | Encrypted, no public address, restorable to any minute of the last 14 days, protected from deletion |
| Files | Encrypted, private, deleted or replaced files kept for 90 days |
| Secrets | Encrypted in Parameter Store, not in Terraform's state or in Git |
| Alerts | Email when the portal is down, the server fails, or the database is full or overloaded |

List prices in Mumbai in December 2026: server about $16 and database about $15 a month. With disks, public address, uptime
check and logs, expect roughly $45 a month before tax, plus a little for emails.

## First setup

You need an AWS account with MFA on its root user, a domain, and on your computer
`brew install awscli jq hashicorp/tap/terraform` and Docker. Sign in with `aws login` or `aws configure sso`, as an administrator but not as root.

**1. Create everything.** The bucket holds Terraform's record of what it created; choose any unused name.

```bash
aws s3 mb s3://YOUR-NAME-terraform-state --region ap-south-1
aws s3api put-bucket-versioning --bucket YOUR-NAME-terraform-state --versioning-configuration Status=Enabled
cd deploy/terraform
cat > terraform.tfvars <<'END'
domain      = "portal.example.in"
mail_domain = "example.in"
alert_email = "you@example.in"
END
terraform init -backend-config="bucket=YOUR-NAME-terraform-state" -backend-config="region=ap-south-1"
terraform apply        # shows what it will create and asks first; takes 10 to 15 minutes
```

AWS sends two emails to confirm the alerts. The "down" alert stays on until step 5.

**2. Back up the encryption key now.** Without it, medical notes and admin sign-ins are lost even if the database is
fine. Keep it in a password manager, not next to a database backup.

```bash
aws ssm get-parameter --region ap-south-1 --with-decryption --name /clinic-portal/FIELD_ENCRYPTION_KEY --query Parameter.Value --output text
```

**3. DNS.** `terraform output dns_records` lists one record for the portal and three for email. Create them where the
domain is managed. The first must work before step 5, or no HTTPS certificate can be issued.

**4. Email and settings.** In the SES console, region Mumbai: request production access (until then it only sends to
addresses you verified), and under *SMTP settings* create SMTP credentials. Then store each value with `deploy/set.sh NAME`:

| Name | Value |
| --- | --- |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | the SMTP credentials |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | your first sign-in; a long, new password |
| `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_ACCESS_TOKEN` | from Meta; `none` until you have them, patients get emails, so nothing is missing |
| `WHATSAPP_APP_SECRET` | from Meta; until then the output of `openssl rand -hex 32`, never something guessable |
| `WHATSAPP_VERIFY_TOKEN` | output of `openssl rand -hex 32`; you enter the same in Meta's webhook settings |

**5. Deploy** with `deploy/deploy.sh`, open the portal **straight away** and sign in to set up your authenticator app.
Then overwrite the first password: `deploy/set.sh BOOTSTRAP_ADMIN_PASSWORD`, value `used`.

**6. Meta's webhook** is `https://<domain>/webhooks/whatsapp`.

## New versions

`deploy/deploy.sh` deploys the current commit; run the tests first. The portal is away for about a minute, so do it
outside clinic hours. `deploy/deploy.sh <commit>` goes back to one of the last versions. **Database changes are not
undone by going back**: if a version changed the database, check first that the older one can work with it.

Once a month, install system updates (a few minutes of downtime):

```bash
aws ssm start-session --region ap-south-1 --target $(terraform -chdir=deploy/terraform output -raw instance_id)
sudo dnf upgrade -y --releasever=latest && sudo reboot
```

`start-session` needs `brew install --cask session-manager-plugin`.

## When something is wrong

- **Logs:** CloudWatch, log group `/clinic-portal`, or `sudo docker compose ps` in `/opt/clinic-portal` on the server.
- **No HTTPS certificate:** the portal's DNS record does not point to the server yet; look at the `web` log.
- **"Still to be set":** a value of step 4 is missing.

## Restoring the database

Practise this once before real patients, and then every three months. It creates a second database next to the first:

```bash
aws rds restore-db-instance-to-point-in-time --region ap-south-1 --source-db-instance-identifier clinic-portal \
  --target-db-instance-identifier clinic-portal-restored --restore-time 2026-12-24T09:30:00Z \
  --db-instance-class db.t4g.micro --db-subnet-group-name clinic-portal --no-publicly-accessible \
  --deletion-protection --vpc-security-group-ids "$(aws ec2 describe-security-groups --region ap-south-1 \
  --filters Name=group-name,Values=clinic-portal-db --query 'SecurityGroups[0].GroupId' --output text)"
```

To use it, put its address into `DB_URL` in Parameter Store (same name and password) and deploy. Until
`deploy/terraform` knows the new database, do not run `terraform apply`: it would switch back to the old one.
For a practice run, delete the restored database afterwards.

## Growing

Bigger server or database: `instance_type` (ARM types only) and `db_instance_class` in `terraform.tfvars`, then `terraform apply`; both
restart. `db_multi_az = true` adds a standby database. One server means a failure takes the portal down until AWS has
moved it, usually minutes. Past about 50 clinics, move to several servers as the architecture document describes.
