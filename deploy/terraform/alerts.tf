resource "aws_cloudwatch_log_group" "app" {
  name              = "/${local.name}"
  retention_in_days = 90
}

resource "aws_sns_topic" "alerts" {
  name = "${local.name}-alerts"
}

resource "aws_sns_topic_subscription" "alerts" {
  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "email"
  endpoint  = var.alert_email
}

resource "aws_cloudwatch_metric_alarm" "server" {
  alarm_name          = "${local.name}-server-failed"
  alarm_description   = "The server does not respond. AWS moves it to other hardware by itself."
  namespace           = "AWS/EC2"
  metric_name         = "StatusCheckFailed_System"
  dimensions          = { InstanceId = aws_instance.app.id }
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  alarm_actions       = [aws_sns_topic.alerts.arn, "arn:aws:automate:${local.region}:ec2:recover"]
}

resource "aws_cloudwatch_metric_alarm" "database" {
  for_each = {
    space = ["FreeStorageSpace", "LessThanThreshold", 3 * 1024 * 1024 * 1024, "Less than 3 GB left for the database"]
    cpu   = ["CPUUtilization", "GreaterThanThreshold", 85, "The database has been busy for 15 minutes; it may need a bigger class"]
  }
  alarm_name          = "${local.name}-database-${each.key}"
  alarm_description   = each.value[3]
  namespace           = "AWS/RDS"
  metric_name         = each.value[0]
  dimensions          = { DBInstanceIdentifier = aws_db_instance.main.identifier }
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 3
  comparison_operator = each.value[1]
  threshold           = each.value[2]
  alarm_actions       = [aws_sns_topic.alerts.arn]
}

# ---- Is the portal reachable from outside, with its database and queue?

resource "aws_route53_health_check" "portal" {
  fqdn              = var.domain
  type              = "HTTPS"
  port              = 443
  resource_path     = "/healthz"
  request_interval  = 30
  failure_threshold = 3
  tags              = { Name = local.name }
}

resource "aws_sns_topic" "uptime" {
  provider = aws.virginia
  name     = "${local.name}-uptime"
}

resource "aws_sns_topic_subscription" "uptime" {
  provider  = aws.virginia
  topic_arn = aws_sns_topic.uptime.arn
  protocol  = "email"
  endpoint  = var.alert_email
}

resource "aws_cloudwatch_metric_alarm" "portal" {
  provider            = aws.virginia
  alarm_name          = "${local.name}-down"
  alarm_description   = "https://${var.domain} does not work"
  namespace           = "AWS/Route53"
  metric_name         = "HealthCheckStatus"
  dimensions          = { HealthCheckId = aws_route53_health_check.portal.id }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 1
  comparison_operator = "LessThanThreshold"
  alarm_actions       = [aws_sns_topic.uptime.arn]
  ok_actions          = [aws_sns_topic.uptime.arn]
}
