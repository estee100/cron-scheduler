# Cron Scheduler (Cron-as-a-Service)

A minimal distributed job scheduler built with **Java 17 + Spring Boot**, **PostgreSQL** for job metadata/execution history, and a pluggable queue implementation: **Redis** (default) or **AWS SQS**. Multiple worker instances can run in parallel to process jobs.

## High-level architecture

- **API / Scheduler service (`scheduler` profile)**:
  - Exposes REST endpoints to create/update/delete jobs and to view jobs/executions.
  - Stores job definitions and execution history in Postgres.
  - Periodically scans for due jobs (based on cron expressions) and enqueues executions into Redis.
- **Worker service (`worker` profile)**:
  - Consumes execution messages from Redis.
  - Executes jobs as outbound HTTP requests (configurable method, URL, body, headers).
  - Handles retries with simple exponential backoff and records results in Postgres.
- **Queue**:
  - Redis list (`job-executions` by default) or AWS SQS queue, selected via configuration (`queue.type`).
- **Infra**:
  - `docker-compose.yml` for local Postgres + Redis + separate scheduler/worker containers.
  - `infra/terraform/main.tf` skeleton for AWS SQS + Postgres (RDS) if you want to move the queue/database to AWS.

## Running locally with Docker Compose

From the `cron-scheduler` directory:

```bash
docker compose up --build
```

This will start:

- `postgres` on `localhost:5432` (db: `cron_scheduler`, user/pass: `cron` / `cron`)
- `redis` on `localhost:6379`
- `scheduler` (Spring Boot app with `SPRING_PROFILES_ACTIVE=scheduler` on `localhost:8080`)
- `worker` (Spring Boot app with `SPRING_PROFILES_ACTIVE=worker`)

## REST API overview

All endpoints are served from the **scheduler** container on `http://localhost:8080`.
Interactive docs are available via **Swagger UI** at:

- `http://localhost:8080/swagger-ui/index.html`

### Create a job

```http
POST /api/jobs
Content-Type: application/json

{
  "name": "Ping example service",
  "cronExpression": "0 */5 * * * *",
  "targetUrl": "https://httpbin.org/post",
  "httpMethod": "POST",
  "body": "{\"hello\": \"world\"}",
  "headersJson": "{\"Content-Type\": \"application/json\"}",
  "maxRetries": 3
}
```

- `cronExpression` uses Spring cron syntax (`second minute hour day-of-month month day-of-week`).
- On creation, the system computes `nextRunAt` from the cron expression.

### List jobs

```http
GET /api/jobs
```

### Get a job

```http
GET /api/jobs/{id}
```

### Update a job

```http
PUT /api/jobs/{id}
Content-Type: application/json

{
  "cronExpression": "0 */1 * * * *",
  "maxRetries": 5
}
```

All fields are optional; only provided fields are updated. Updating the cron will also recalculate `nextRunAt`.

### Pause / resume a job

```http
POST /api/jobs/{id}/pause
POST /api/jobs/{id}/resume
```

### Delete a job

```http
DELETE /api/jobs/{id}
```

### List executions

```http
GET /api/executions?page=0&size=20
```

### Get single execution

```http
GET /api/executions/{id}
```

## How scheduling and workers behave

- The **scheduler** (profile `scheduler`) runs every `scheduler.poll-interval-ms` (default 5000 ms):
  - Finds all `ACTIVE` jobs whose `nextRunAt <= now`.
  - Creates a `JobExecution` row (status `PENDING`, `attempt = 0`).
  - Pushes an `ExecutionMessage` into the configured queue (Redis or SQS).
  - Advances the job's `nextRunAt` based on its cron expression.
- The **worker** (profile `worker`) polls the configured queue every `worker.poll-interval-ms` (default 1000 ms):
  - Takes an `ExecutionMessage`, marks the execution `RUNNING`, then performs the HTTP call.
  - On success: sets status `SUCCESS`, saves HTTP status + body snippet.
  - On failure: sets status `FAILED`, and if `attempt < maxRetries`:
    - Schedules a retry with exponential backoff (up to `worker.max-backoff-seconds`).
    - Re-enqueues the same execution with incremented attempt.

This gives you **at-least-once-like** execution semantics from the application perspective (retries after failures may result in multiple deliveries). Because both Redis and SQS messages are removed as they are polled, a worker crash after dequeue but before persisting results can result in a lost execution; endpoints should be idempotent and you can tune retry/cron behavior to your tolerance.

## Configuration

Key properties (`src/main/resources/application.yml`):

- **Postgres**:
  - `spring.datasource.url` (default `jdbc:postgresql://localhost:5432/cron_scheduler`)
  - `spring.datasource.username` / `spring.datasource.password`
- **Redis**:
  - `spring.data.redis.host` (default `localhost`)
  - `spring.data.redis.port` (default `6379`)
- **Scheduler / worker timings**:
  - `scheduler.poll-interval-ms`
  - `worker.poll-interval-ms`
  - `worker.max-backoff-seconds` (default `30`)
- **Queue configuration**:
  - `queue.type`: `redis` (default) or `sqs`
  - `queue.executions-key`: Redis list key (default `job-executions`)
  - `queue.sqs.queue-url`: SQS queue URL (e.g. from Terraform output)
  - `queue.sqs.region`: AWS region for SQS client (default `us-west-2`)

Override any of these with environment variables when running containers.

## Terraform (optional AWS infra)

`infra/terraform/main.tf` includes a minimal example:

- `aws_sqs_queue` for job executions.
- `aws_db_instance` for Postgres (RDS).

To use SQS with the app:

1. Apply the Terraform in `infra/terraform`.
2. Set:
   - `QUEUE_SQS_URL` to the output `sqs_queue_url`.
   - `QUEUE_SQS_REGION` (or override `queue.sqs.region`).
   - `queue.type=sqs` (e.g. via `SPRING_APPLICATION_JSON` or profile-specific config).
3. Ensure AWS credentials are available to the container (environment/instance role/etc.) so the SDK can call SQS.

To use the Terraform skeleton:

```bash
cd infra/terraform
terraform init
terraform apply
```

Review and customize it (VPC, security groups, credentials, etc.) before using in any real environment.

