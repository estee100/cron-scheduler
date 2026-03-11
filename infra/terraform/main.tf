terraform {
  required_version = ">= 1.6.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" {
  type        = string
  description = "AWS region to deploy into"
  default     = "us-west-2"
}

variable "project_name" {
  type        = string
  description = "Project name prefix for resources"
  default     = "cron-scheduler"
}

resource "aws_sqs_queue" "job_executions" {
  name                       = "${var.project_name}-job-executions"
  # Keep this larger than the application's maximum retry backoff to avoid
  # messages becoming visible again while a worker is still handling retries.
  visibility_timeout_seconds = 300
  message_retention_seconds  = 345600
}

# Skeleton RDS instance for Postgres (not production-ready).
resource "aws_db_instance" "postgres" {
  allocated_storage      = 20
  engine                 = "postgres"
  engine_version         = "16.1"
  instance_class         = "db.t3.micro"
  username               = "cron"
  password               = "changeme-please"
  db_name                = "cron_scheduler"
  skip_final_snapshot    = true
  deletion_protection    = false
  publicly_accessible    = false
  backup_retention_period = 1
}

output "sqs_queue_url" {
  value       = aws_sqs_queue.job_executions.id
  description = "URL of the SQS queue for job executions"
}

output "rds_endpoint" {
  value       = aws_db_instance.postgres.address
  description = "Postgres endpoint hostname"
}

