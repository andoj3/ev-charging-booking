# EV Charging Booking

![CI](https://github.com/andoj3/ev-charging-booking/actions/workflows/ci.yml/badge.svg?branch=develop)

A booking system for EV charging stations, built with microservices. Final year project for my BSc in Computer Science.

Still in progress. At the moment the four services run, each with its own database, behind an API gateway. Drivers can register and log in, and get a signed token (RS256). The web app shows a live status page for the services. Station search and booking come next.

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

You need Docker Desktop. From the repo root:

```bash
cp infra/.env.example infra/.env
```

Generate your own signing key for login tokens (Git Bash, from the repo root; never commit it):

```bash
grep -v '^AUTH_JWT_PRIVATE_KEY=' infra/.env > infra/.env.tmp && mv infra/.env.tmp infra/.env
echo "AUTH_JWT_PRIVATE_KEY=$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 | openssl pkcs8 -topk8 -nocrypt -outform DER | openssl base64 -A)" >> infra/.env
```

In `infra/.env`, also replace the placeholders of `AUTH_SUPER_ADMIN_EMAIL` and `AUTH_SUPER_ADMIN_PASSWORD` (8 to 64 characters, at least one letter and one digit). Auth creates this first Super Admin once, while the database has no Super Admin, and refuses to start until they are valid. Quote the password if it contains `$`.

```bash
cd infra
docker compose up --build
```

Then open http://localhost:8080 for the status page. The pings also go through the gateway, for example http://localhost:8080/api/auth/ping or http://localhost:8080/api/stations/ping.

Register with `POST /api/auth/register` (`email`, `password`, `displayName`) and log in with `POST /api/auth/login` (`email`, `password`), which returns a token.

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
