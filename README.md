# EV Charging Booking

![CI](https://github.com/andoj3/ev-charging-booking/actions/workflows/ci.yml/badge.svg?branch=develop)

A booking system for EV charging stations, built with microservices. Final year project for my BSc in Computer Science.

Still in progress. At the moment the four services run, each with its own database. The API gateway and the web app come next.

## Tech

- Java 25, Spring Boot 4
- PostgreSQL 17 (one database per service), Flyway
- RabbitMQ
- Docker Compose
- GitHub Actions

## Services

| Service | Port |
| --- | --- |
| auth-service | 8081 |
| station-service | 8082 |
| booking-service | 8083 |
| analytics-service | 8084 |

RabbitMQ management UI: 15672.

## Run

You need Docker Desktop.

```bash
cd infra
cp .env.example .env
docker compose up --build
```

Then open http://localhost:8081/api/auth/ping or http://localhost:8081/actuator/health.

## Tests

Docker has to be running, because the tests start a PostgreSQL container.

```bash
cd services/auth-service
./mvnw verify
```
