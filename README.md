# EV Charging Booking

![CI](https://github.com/andoj3/ev-charging-booking/actions/workflows/ci.yml/badge.svg?branch=develop)

A booking system for EV charging stations, built with microservices. Final year project for my BSc in Computer Science.

Still in progress. At the moment the four services run, each with its own database, behind an API gateway. The web app shows a live status page for the services. Login and booking come next.

## Tech

- Java 25, Spring Boot 4, Spring Cloud Gateway
- Angular 21, nginx
- PostgreSQL 17 (one database per service), Flyway
- RabbitMQ
- Docker Compose
- GitHub Actions

## Services

| Part | Port |
| --- | --- |
| gateway | 8080 (published) |
| web | 80 (inside Docker) |
| auth-service | 8081 (inside Docker) |
| station-service | 8082 (inside Docker) |
| booking-service | 8083 (inside Docker) |
| analytics-service | 8084 (inside Docker) |

Everything goes through the gateway on 8080. RabbitMQ management UI: 15672.

## Run

You need Docker Desktop.

```bash
cd infra
cp .env.example .env
docker compose up --build
```

Then open http://localhost:8080 for the status page. The pings also go through the gateway, for example http://localhost:8080/api/auth/ping or http://localhost:8080/api/stations/ping.

## Tests

Docker has to be running, because the tests start a PostgreSQL container.

```bash
cd services/auth-service
./mvnw verify
```

Web app:

```bash
cd web
npm ci
npm test
```
