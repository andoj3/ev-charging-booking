# EV Charging Station Booking Platform

![CI](https://github.com/andoj3/ev-charging-booking/actions/workflows/ci.yml/badge.svg?branch=develop)

A booking platform for EV charging stations, built as microservices. Drivers find stations, see which connectors are free, reserve a slot and cancel it again. Admins manage stations and see usage analytics.

It is the practical part of my BSc Computer Science dissertation, which looks at how a microservice design affects scalability, fault isolation and deployment compared with a monolith. The main technical problem is stopping two drivers from booking the same slot at the same time.

The project is still in progress. At the moment the four services start, run their database migrations and report their health. The API gateway and the web client are being added.

## Stack

- Java 25 and Spring Boot 4 for the services
- PostgreSQL 17, one database per service (Flyway for migrations)
- RabbitMQ for messages between services
- Docker and Docker Compose for running everything locally
- GitHub Actions for build and test
- Planned: Spring Cloud Gateway, an Angular web client with a map, deployment to Azure

## Architecture

```mermaid
flowchart LR
    client[Web client] --> gw[API gateway]
    gw --> auth[Auth service]
    gw --> station[Station service]
    gw --> booking[Booking service]
    gw --> analytics[Analytics service]
    auth --> authdb[(auth-db)]
    station --> stationdb[(station-db)]
    booking --> bookingdb[(booking-db)]
    analytics --> analyticsdb[(analytics-db)]
    station -.-> mq{{RabbitMQ}}
    booking -.-> mq
    mq -.-> analytics
```

Each service owns its data and no service reads another service's database. Data from other services comes through their APIs or through events on RabbitMQ.

## Services

| Service | Folder | Port | Database |
| --- | --- | --- | --- |
| Authentication | `services/auth-service` | 8081 | `auth-db` |
| Station management | `services/station-service` | 8082 | `station-db` |
| Booking | `services/booking-service` | 8083 | `booking-db` |
| Analytics | `services/analytics-service` | 8084 | `analytics-db` |
| RabbitMQ UI | | 15672 | |

Until the gateway is added, the service ports are published directly so each one can be checked on its own.

## Prerequisites

- Docker Desktop (with Compose v2), running
- JDK 25, only for running the tests outside Docker
- Git

Maven is not needed: each service has the Maven wrapper (`mvnw`).

## Run everything

```bash
cd infra
cp .env.example .env      # first time only, then change the passwords
docker compose up --build
```

The first build downloads a lot and takes several minutes. Later builds are much faster.

Check it works:

- `http://localhost:8081/api/auth/ping` (also `8082/api/station/ping`, `8083/api/booking/ping`, `8084/api/analytics/ping`)
- `http://localhost:8081/actuator/health` shows `UP` with a `db` component
- `docker compose ps` shows 9 containers, all `healthy`
- RabbitMQ UI at `http://localhost:15672` (user and password from `infra/.env`)

Stop with `docker compose down`. Add `-v` to also delete the database volumes.

## Run the tests

Docker must be running: the tests start a throwaway PostgreSQL with Testcontainers.

```bash
cd services/auth-service
./mvnw verify             # Windows PowerShell: .\mvnw.cmd verify
```

Repeat in each service folder. The same command runs for every service in CI.

## Fault isolation demo

```bash
cd infra
docker compose stop booking-db
docker compose ps         # booking-service becomes unhealthy, the rest stay healthy
docker compose start booking-db
```

## Project layout

```
services/       one Spring Boot project per service
infra/          docker-compose.yml and .env.example
.github/        CI workflow
```

## Troubleshooting

- **Port already in use:** change the port in `infra/.env` (for example `AUTH_PORT=9081`).
- **Windows: "An attempt was made to access a socket in a way forbidden by its access permissions":** Windows reserves some port ranges for Hyper-V. List them with `netsh interface ipv4 show excludedportrange protocol=tcp` and pick a port outside them.
- **Service keeps restarting with `Migrations have failed validation`:** a migration file was edited after it ran. Add a new `V<n>__*.sql` instead. Locally, with no data to keep, `docker compose down -v` resets the databases.
- **`required variable ... is missing a value`:** create `infra/.env` first (see above).
- **Slow or out of memory:** the stack needs about 4 GB. Check Docker Desktop, Settings, Resources.
