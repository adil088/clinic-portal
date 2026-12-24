# Settings of the backend, kept encrypted in Parameter Store and read by remote.sh at every deployment.
# Secrets are write-only: Terraform creates them once and keeps them out of its state file.

locals {
  generated = toset(["DB_PASSWORD", "RABBITMQ_PASSWORD", "JWT_SECRET", "FIELD_ENCRYPTION_KEY"])
  base64    = toset(["JWT_SECRET", "FIELD_ENCRYPTION_KEY"])

  # filled in by hand, see README.md; a deployment refuses to start until they are
  by_hand = toset(["MAIL_USERNAME", "MAIL_PASSWORD", "BOOTSTRAP_ADMIN_EMAIL", "BOOTSTRAP_ADMIN_PASSWORD",
  "WHATSAPP_PHONE_NUMBER_ID", "WHATSAPP_ACCESS_TOKEN", "WHATSAPP_APP_SECRET", "WHATSAPP_VERIFY_TOKEN"])

  plain = {
    DB_URL      = "jdbc:postgresql://${aws_db_instance.main.endpoint}/medconnect?sslmode=verify-full&sslrootcert=/app/rds-ca.pem"
    DB_USERNAME = "medconnect"
    MAIL_HOST   = "email-smtp.${local.region}.amazonaws.com"
    EMAIL_FROM  = "no-reply@${var.mail_domain}"
    S3_BUCKET   = aws_s3_bucket.files.bucket
    S3_REGION   = local.region
  }
}

ephemeral "random_password" "generated" {
  for_each = local.generated
  length   = 32
  special  = false
}

resource "aws_ssm_parameter" "generated" {
  for_each = local.generated
  name     = "${local.parameter_path}/${each.key}"
  type     = "SecureString"
  value_wo = (contains(local.base64, each.key)
    ? base64encode(ephemeral.random_password.generated[each.key].result)
  : ephemeral.random_password.generated[each.key].result)
  value_wo_version = 1 # never change: a new FIELD_ENCRYPTION_KEY makes medical notes unreadable
  lifecycle { prevent_destroy = true }
}

# read back, so that the database gets the stored password even if an earlier run broke off half-way
ephemeral "aws_ssm_parameter" "db_password" {
  arn = aws_ssm_parameter.generated["DB_PASSWORD"].arn
}

resource "aws_ssm_parameter" "by_hand" {
  for_each         = local.by_hand
  name             = "${local.parameter_path}/${each.key}"
  type             = "SecureString"
  value_wo         = "CHANGE_ME"
  value_wo_version = 1
}

resource "aws_ssm_parameter" "plain" {
  for_each = local.plain
  name     = "${local.parameter_path}/${each.key}"
  type     = "String"
  value    = each.value
}
