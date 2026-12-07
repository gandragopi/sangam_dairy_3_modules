

# Customer Backend - Support Management Test Setup

## 1. Purpose

This document describes how to configure and execute the Customer

Backend automated tests using an isolated PostgreSQL test database.

The tests must never run against development, shared, staging,

pre-production, or production databases.

## 2. Prerequisites

- Java JDK 21

- Apache Maven

- PostgreSQL

- PowerShell for Windows

- Access to the Customer Backend repository

- PostgreSQL administrator access for initial test database setup

## 3. Dedicated Test Database

Required database configuration:

- Host: 127.0.0.1

- Port: 5432

- Database: sangam_dairy_support_test

- Username: sangam_dairy_support_test_user

- JDBC URL: jdbc:postgresql://127.0.0.1:5432/sangam_dairy_support_test

Connect to PostgreSQL as an administrator and execute the following

SQL statements for a new test database setup.

```sql

CREATE ROLE sangam_dairy_support_test_user

    WITH LOGIN

    NOSUPERUSER

    NOCREATEDB

    NOCREATEROLE

    NOREPLICATION

    NOBYPASSRLS;

```

Set the role password securely using the following psql command:

```sql

\password sangam_dairy_support_test_user

```

Create the dedicated database:

```sql

CREATE DATABASE sangam_dairy_support_test

    OWNER sangam_dairy_support_test_user

    ENCODING 'UTF8';

REVOKE ALL ON DATABASE sangam_dairy_support_test FROM PUBLIC;

GRANT CONNECT ON DATABASE sangam_dairy_support_test

    TO sangam_dairy_support_test_user;

```

If the database or role already exists, verify its configuration

instead of dropping or recreating it.

## 4. PostgreSQL Access Isolation

Locate the active PostgreSQL authentication configuration:

```sql

SHOW hba_file;

```

Back up the existing pg_hba.conf file before modifying it.

Add the following rules before broader authentication rules:

```text

local   sangam_dairy_support_test   sangam_dairy_support_test_user                         scram-sha-256

host    sangam_dairy_support_test   sangam_dairy_support_test_user   127.0.0.1/32          scram-sha-256

host    sangam_dairy_support_test   sangam_dairy_support_test_user   ::1/128               scram-sha-256

local   all                        sangam_dairy_support_test_user                         reject

host    all                        sangam_dairy_support_test_user   0.0.0.0/0             reject

host    all                        sangam_dairy_support_test_user   ::/0                  reject

```

These rules restrict the dedicated test user to the dedicated

test database.

Validate the authentication configuration as an administrator:

```sql

SELECT line_number, error

FROM pg_hba_file_rules

WHERE error IS NOT NULL;

```

The query must return zero rows.

Reload the configuration:

```sql

SELECT pg_reload_conf();

```

Verify that the dedicated test user can connect to its own database

and cannot connect to other databases.

Do not grant additional privileged roles to the test user.

Do not modify shared or production PostgreSQL authentication

configuration using these instructions.

## 5. Configure Test Environment Variables

Open PowerShell in the Customer Backend project directory.

Stop locally running Customer and Admin Backend applications

before executing the automated tests.

Configure the database password without displaying it:

```powershell

$securePassword = Read-Host "Enter Support test database password" -AsSecureString

$env:SUPPORT_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new("", $securePassword).Password

$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:5432/sangam_dairy_support_test"

$env:SPRING_DATASOURCE_USERNAME = "sangam_dairy_support_test_user"

$env:SPRING_DATASOURCE_PASSWORD = $env:SUPPORT_TEST_DB_PASSWORD

$env:SPRING_DATASOURCE_DRIVER_CLASS_NAME = "org.postgresql.Driver"

$env:SPRING_FLYWAY_ENABLED = "true"

$env:SPRING_FLYWAY_CLEAN_DISABLED = "true"

$env:SPRING_FLYWAY_BASELINE_ON_MIGRATE = "false"

$env:SPRING_JPA_HIBERNATE_DDL_AUTO = "validate"

$env:SPRING_JPA_SHOW_SQL = "false"

$env:SPRING_MAIL_TEST_CONNECTION = "false"

```

Use local test-only mail configuration. Do not use production

SMTP credentials during automated testing.

## 6. Configure Test Service JWT

Generate a random 256-bit secret exclusively for automated testing.

```powershell

$secretBytes = New-Object byte[] 32

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()

$rng.GetBytes($secretBytes)

$rng.Dispose()

$env:SUPPORT_SERVICE_JWT_SECRET = [Convert]::ToBase64String($secretBytes)

[Array]::Clear($secretBytes, 0, $secretBytes.Length)

$env:SUPPORT_SERVICE_JWT_ISSUER = "sangam-dairy-admin"

$env:SUPPORT_SERVICE_JWT_AUDIENCE = "sangam-dairy-customer"

$env:SUPPORT_SERVICE_JWT_SUBJECT = "admin-backend"

$env:SUPPORT_SERVICE_JWT_SCOPE = "support:internal"

$env:SUPPORT_SERVICE_JWT_MAX_LIFETIME_SECONDS = "300"

```

Never commit actual database passwords, JWT secrets, SMTP

credentials, or production environment files to Git.

These environment variables apply to the current PowerShell

session and processes started from it.

## 7. Database Safety Initializer

The TestDatabaseSafetyInitializer executes before the Spring

application context is refreshed.

It verifies:

- Exact dedicated test database JDBC URL.

- Exact dedicated test database username.

- Password supplied through SUPPORT_TEST_DB_PASSWORD.

- Hibernate schema validation mode.

- Flyway enabled.

- Flyway clean disabled.

- Flyway baseline-on-migrate disabled.

- Absence of common unsafe datasource overrides.

- Actual PostgreSQL database identity.

- Actual PostgreSQL current user and session user.

- Absence of privileged PostgreSQL role attributes.

The initializer is registered in:

- SangamDairyBackendApplicationTests

- SupportTimestampSerializationTests

- SupportManagementIntegrationTests

Successful verification produces:

```text

TEST DATABASE SAFETY CHECK PASSED: sangam_dairy_support_test / sangam_dairy_support_test_user

```

Unsafe configuration produces:

```text

TEST DATABASE SAFETY CHECK FAILED

```

Do not bypass or remove the initializer to resolve a test failure.

The initializer is an additional safety layer. PostgreSQL access

restrictions must also remain in place.

It does not replace database isolation or protect against every

possible custom datasource configuration.

## 8. Database Migrations

Flyway manages the schema of the dedicated test database.

Current Support branch migrations:

- V1__initial_schema.sql

- V2__support_timestamps_to_timestamptz.sql

The Support timestamp migration uses PostgreSQL TIMESTAMP(6)

WITH TIME ZONE and preserves existing NULL values.

Existing Support timestamps are interpreted using Asia/Kolkata

during the migration.

Do not use Hibernate ddl-auto=update, create, or create-drop

for these tests.

Do not enable Flyway clean.

Do not rename, modify, or delete previously applied migration

files without reviewing migration history and coordinating

with the backend team.

Migration version coordination with other backend branches

must be completed before integration.

Shared and staging migration history has not yet been verified.

## 9. Execute Automated Tests

Compile production source code:

```powershell

mvn clean compile

```

Compile production and test source code:

```powershell

mvn clean test-compile

```

Execute Support Management integration tests:

```powershell

mvn test "-Dtest=SupportManagementIntegrationTests" "-DargLine=-Xms128m -Xmx768m -XX:+UseSerialGC"

```

Execute the full regression suite:

```powershell

mvn clean test "-DargLine=-Xms128m -Xmx768m -XX:+UseSerialGC"

```

For machines with limited available memory, Maven memory usage

can be restricted before executing the tests:

```powershell

$env:MAVEN_OPTS = "-Xms128m -Xmx512m"

```

Expected full regression result for the current Support fix branch:

```text

Tests run: 19, Failures: 0, Errors: 0, Skipped: 0

BUILD SUCCESS

```

## 10. Automated Test Coverage

The Support Management integration tests cover:

- Admin reply HTTP 201 response.

- Reply persistence and timestamp consistency.

- Invalid status transition HTTP 409 response.

- Invalid status value rejection.

- Ticket status lifecycle.

- Resolution, reopening, and closure timestamps.

- Ticket assignment and reassignment.

- Assignment and status audit records.

- Missing and invalid service JWT rejection.

- Incorrect JWT scope rejection.

- Invalid JWT signature and claims.

- Legacy public Support endpoint restrictions.

- UTC timestamp serialization and microsecond precision.

- NULL timestamp preservation.

- Closed ticket modification restrictions.

- Transaction rollback when audit persistence fails.

- Pagination and date-range validation.

Synthetic test records are created and cleaned up by the

integration tests.

The dedicated test database must not contain real customer data.

## 11. Verification Results

Verification completed on 7 December 2026:

- Production source compilation: PASSED.

- Test source compilation: PASSED.

- Support integration tests: 16 passed.

- Full regression suite: 19 passed.

- Positive database safety verification: PASSED.

- Incorrect database URL rejection: PASSED.

- Live Admin-to-Customer Support integration: PASSED.

- Synthetic live integration test data cleanup: COMPLETED.

The incorrect database URL was rejected during application

initialization before Flyway and Hibernate initialization.

Other unsafe configuration rejection conditions have not all

been independently tested.

## 12. Troubleshooting

### Database safety check failed

Verify the dedicated database URL, username, password,

Flyway configuration, and Hibernate schema validation mode.

Check that no separate Flyway datasource or unsafe datasource

override is configured.

### PostgreSQL authentication failed

Verify the dedicated test database password and PostgreSQL

authentication rules.

Do not switch to the postgres administrator account to

bypass the failure.

### Missing Support service JWT configuration

Configure the Support service JWT environment variables

in the same PowerShell session used to execute Maven.

### Flyway migration validation failed

Review the migration history and migration files.

Do not use Flyway clean, repair, or migration renumbering

as an automatic workaround.

### Insufficient memory

Stop unused local backend processes and unnecessary

applications before executing Maven tests.

### Test failure reports

Review the Maven Surefire reports located at:

target/surefire-reports/

## 13. Team and CI Requirements

Every developer or CI environment executing these integration

tests must provision the dedicated PostgreSQL test database,

restricted database role, and required environment variables.

CI runners must provide an isolated PostgreSQL instance

accessible using the configured loopback JDBC URL.

Use securely managed test credentials.

Do not configure automated tests to use shared application

databases.

Production deployment and migration integration require

separate verification and approval.
