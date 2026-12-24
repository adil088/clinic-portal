terraform {
  required_version = ">= 1.11"
  required_providers {
    aws    = { source = "hashicorp/aws", version = "~> 6.75" }
    random = { source = "hashicorp/random", version = "~> 3.7" }
  }
  backend "s3" {
    key          = "clinic-portal.tfstate"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = "ap-south-1" # Mumbai: patient data stays in India
  default_tags { tags = { Project = "clinic-portal" } }
}

# Route 53 reports uptime checks only here. No patient data is stored in this region.
provider "aws" {
  alias  = "virginia"
  region = "us-east-1"
  default_tags { tags = { Project = "clinic-portal" } }
}

variable "domain" {
  description = "Address of the portal, e.g. portal.example.in"
  type        = string
  validation {
    condition     = can(regex("^([a-z0-9-]+\\.)+[a-z]{2,}$", var.domain))
    error_message = "Only the host name in lower case, without https://."
  }
}

variable "mail_domain" {
  description = "Domain that emails are sent from, e.g. example.in"
  type        = string
}

variable "alert_email" {
  description = "Gets a message when something is wrong"
  type        = string
}

variable "instance_type" {
  description = "Must be an ARM type (t4g, m7g, ...)"
  type        = string
  default     = "t4g.medium"
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_multi_az" {
  description = "Standby database in a second data centre; doubles the cost of the database"
  type        = bool
  default     = false
}

data "aws_caller_identity" "me" {}
data "aws_region" "here" {}

locals {
  name           = "clinic-portal"
  region         = data.aws_region.here.region
  account        = data.aws_caller_identity.me.account_id
  parameter_path = "/${local.name}"
}

output "region" { value = local.region }
output "domain" { value = var.domain }
output "registry" { value = split("/", aws_ecr_repository.app["backend"].repository_url)[0] }
output "instance_id" { value = aws_instance.app.id }
output "log_group" { value = aws_cloudwatch_log_group.app.name }
output "parameter_path" { value = local.parameter_path }
output "dns_records" {
  description = "Create these where the domain is managed"
  value = concat(
    ["${var.domain}  A  ${aws_eip.app.public_ip}"],
    [for t in aws_sesv2_email_identity.mail.dkim_signing_attributes[0].tokens :
    "${t}._domainkey.${var.mail_domain}  CNAME  ${t}.dkim.amazonses.com"],
  )
}
