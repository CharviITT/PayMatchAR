# PayMatch AR

Smart Invoice Management and Payment Reconciliation System.

PayMatch AR is a Java Spring Boot application with a browser UI and a MySQL backend. Finance Admins, AR Clerks, and Auditors manage the invoice-to-cash lifecycle: client credit profiles, itemized invoices, payment matching, suspense resolution, credit notes, period locks, aging reports, notifications, and an AI reconciliation assistant.

## Architecture

```
Browser UI  →  REST Controller  →  Service  →  Strategy / RuleEngine  →  Repository (JDBC)  →  MySQL
```

- `controller` — HTTP API and session attribution
- `service` — business workflows and transactions
- `strategy` — prioritized payment matching
- `rule` — period lock, credit limit, duplicates, tolerance, hold exclusion
- `repository` — JDBC `PreparedStatement` persistence
- `service.ai` — `IAIService` adapters with offline fallback
- `service.notification` — console, email outbox, WhatsApp share links
- `src/main/resources/static` — web dashboard
- `app_settings` / `lookup_values` — live business rules, currency, prefixes, and payment modes

## Prerequisites

- Java 17+
- Maven 3.9+
- MySQL 8+

Create the database:

```sql
CREATE DATABASE paymatch_ar;
```

Set credentials if they differ from the defaults in `application.properties`:

```
MYSQL_PASSWORD=your_password
```

Optional AI keys:

```
GEMINI_API_KEY=...
GROQ_API_KEY=...
PAYMATCH_AI_PROVIDER=gemini
```

If no key is set, the rule-based fallback adapter is used.

## Run

```bash
mvn spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080).

## Personas

The login screen can sign in as Finance Admin, AR Clerk, or Auditor. Each persona sees only the actions that role is allowed to perform.

## Demo accounts

| Role | Email | Password |
| --- | --- | --- |
| Finance Admin | admin@paymatch.local | Password123 |
| AR Clerk | clerk@paymatch.local | Password123 |
| Auditor | auditor@paymatch.local | Password123 |

After the first admin exists, only a Finance Admin can register more staff.

## Tests

```bash
mvn test
```

## Dynamic configuration

Finance Admins can change currency, tax, credit-note limits, matching tolerance, aging buckets, document prefixes, and payment modes from the Settings screen. The dashboard and forms load those values from `/api/meta`.

## Database scripts

- `src/main/resources/db/schema.sql`
- `src/main/resources/db/seed_data.sql`
