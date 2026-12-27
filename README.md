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
- `service.notification` — reminder emails and staff password-setup emails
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

## Local desktop setup

Use these steps to install PayMatch AR on a laptop and open it in the browser. The commands below are for Windows PowerShell. Run every command from the project folder, the folder that contains `pom.xml`.

### Step 1. Install the required software

Install these three tools first:

1. **Java 17 or newer**  
   Download from [https://adoptium.net](https://adoptium.net).  
   After install, open a new PowerShell window and check:
   ```powershell
   java -version
   ```
   The output must show version 17 or higher.

2. **Maven 3.9 or newer**  
   Download from [https://maven.apache.org/download.cgi](https://maven.apache.org/download.cgi).  
   Add Maven `bin` to the Windows PATH, then check:
   ```powershell
   mvn -version
   ```

3. **MySQL 8 or newer**  
   Download MySQL Community Server from [https://dev.mysql.com/downloads/mysql/](https://dev.mysql.com/downloads/mysql/).  
   During install, set a root password and keep it. You will need that password in Step 4.  
   Leave MySQL running as a Windows service on port `3306`.

Also keep a browser ready, such as Chrome or Edge.

### Step 2. Get the project onto the laptop

Copy or clone the PayMatch AR project to a local folder, for example:

```powershell
cd C:\Users\<your-name>
git clone https://github.com/CharviITT/PayMatchAR.git
cd PayMatchAR
```

If Git is not installed, copy the project folder to the laptop and open PowerShell in that folder.

Confirm you are in the right place:

```powershell
dir pom.xml
```

### Step 3. Create the MySQL database

Open MySQL Command Line Client or MySQL Workbench, sign in as `root`, and run:

```sql
CREATE DATABASE IF NOT EXISTS paymatch_ar;
SHOW DATABASES;
```

`paymatch_ar` must appear in the list. The application creates the tables and demo data automatically on startup. You do not need to run `schema.sql` by hand.

### Step 4. Save local settings

In the project folder, create a file named `application-local.properties`. This file stays on the laptop and is not committed to Git.

Create it with Notepad or VS Code, and put in your own values:

```properties
# MySQL login used by PayMatch AR
spring.datasource.username=root
spring.datasource.password=YOUR_MYSQL_ROOT_PASSWORD

# Gmail used to send staff setup emails and overdue reminders
spring.mail.host=smtp.gmail.com
spring.mail.port=587
spring.mail.username=YOUR_GMAIL_ADDRESS
spring.mail.password=YOUR_GMAIL_APP_PASSWORD
```

Replace:

- `YOUR_MYSQL_ROOT_PASSWORD` with the MySQL root password from Step 1
- `YOUR_GMAIL_ADDRESS` with the Gmail account that will send mail
- `YOUR_GMAIL_APP_PASSWORD` with a Gmail App Password, not the normal Gmail login password

To create a Gmail App Password:

1. Open the Google Account for that Gmail address.
2. Turn on 2-Step Verification.
3. Go to App Passwords.
4. Create a password for Mail.
5. Copy the 16-character password into `spring.mail.password`.

If mail is not configured, the rest of the application still opens, but staff setup emails and reminder emails will fail.

Optional AI keys can also go in the same file:

```properties
paymatch.ai.provider=gemini
paymatch.ai.gemini.api-key=YOUR_GEMINI_KEY
```

If no AI key is set, PayMatch uses the built-in rule-based fallback.

### Step 5. Start the application

In PowerShell, from the project folder:

```powershell
mvn spring-boot:run
```

Wait until the log shows that the application started and Tomcat is running on port `8080`.

Leave this PowerShell window open. Closing it stops the application.

### Step 6. Open the application

In the browser, go to:

[http://localhost:8080](http://localhost:8080)

To confirm the backend is healthy, open:

[http://localhost:8080/api/health](http://localhost:8080/api/health)

A successful response looks like:

```json
{"application":"PayMatch AR","status":"UP","database":"CONNECTED"}
```

### Step 7. Sign in

Use one of the demo accounts on the login page, or type the email and password:

| Role | Email | Password | What this role can do |
| --- | --- | --- | --- |
| Finance Admin | `admin@paymatch.local` | `Password123` | Periods, staff, approvals, settings, and all AR work |
| AR Clerk | `clerk@paymatch.local` | `Password123` | Clients, invoices, payments, matching, reminders |
| Auditor | `auditor@paymatch.local` | `Password123` | Read-only review of ledgers and reports |

After login, the first screen is the Executive Dashboard.

### Step 8. Use the main screens

1. **Dashboard** — open receivables, overdue balance, holds, suspense, pending approvals, and aging.
2. **Periods & Staff** — Finance Admin creates staff. PayMatch emails the new user a setup code and login link.
3. **Clients & Credits** — onboard clients, view a ledger, apply on-account credit.
4. **Invoices** — create, post, hold, release, and send a reminder.
5. **Credit Notes** — amounts up to the auto-approve limit are approved immediately. Larger amounts wait for Finance Admin approval.
6. **Payments & CSV** — record a payment or import a CSV in this format:  
   `bank_reference,client_id,date,amount,mode,remark`
7. **Suspense Workbench** — review unmatched payments, link them, park them as client credit, or mark them refunded.
8. **AI & Aging Reports** — parse a bank remark, ask an AR question, download the aging CSV.
9. **Settings** — Finance Admin can change tax, credit-note limit, aging buckets, prefixes, and payment modes.

### Step 9. Create a real staff user

1. Sign in as Finance Admin.
2. Open **Periods & Staff**.
3. Enter the staff name, email, and role, then click **Register Staff**.
4. The staff user opens the email, clicks the login link, chooses **First-time staff? Set your password**, enters the setup code, and creates a password.
5. After that, the staff user signs in with email and the new password.

### Step 10. Stop and start again later

To stop the application, click the PowerShell window and press `Ctrl + C`.

To start it again later:

```powershell
cd C:\path\to\PayMatchAR
mvn spring-boot:run
```

Then open [http://localhost:8080](http://localhost:8080) again.

### Common problems

| Problem | What to do |
| --- | --- |
| `java` or `mvn` is not recognized | Close PowerShell, reopen it, and check that Java and Maven are on PATH. |
| `Access denied for user 'root'@'localhost'` | The MySQL password in `application-local.properties` is wrong. Correct it and start again. |
| `Unknown database 'paymatch_ar'` | Run `CREATE DATABASE paymatch_ar;` in MySQL. |
| Port `8080` is already in use | Close the other PayMatch window, or stop the program using port 8080, then start again. |
| Browser shows an old screen | Hard-refresh with `Ctrl + F5`. |
| Reminder or setup email fails | Check the Gmail address and App Password in `application-local.properties`, then restart the app. |
| Login says set your password first | That staff account has not completed first-time password setup. |

This local setup is only for the laptop running the application. Other people cannot open `http://localhost:8080` from their own computers.
