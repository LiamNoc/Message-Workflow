# Message Workflow

A PostgreSQL table for tracking SMS messages between applications and mobile
operators, with Java tools to fill it with random test data and view statistics
in the console or a browser.

## The table

`message_workflow` ([db/schema.sql](db/schema.sql)):

| Column            | Type        | Meaning                                                         |
|-------------------|-------------|-----------------------------------------------------------------|
| `id`              | uuid        | Unique message ID (generated if not supplied)                   |
| `timestamp`       | timestamptz | When the message was created                                    |
| `type`            | char(2)     | `AO` application originated, `MO` mobile originated             |
| `source`          | text        | Customer name                                                   |
| `destination`     | text        | Telephone number                                                |
| `mobile_operator` | text        | Mobile operator, e.g. Vodafone, O2, Tesco Mobile                 |
| `content`         | text        | Message text                                                    |
| `enroute`         | boolean     | Passed on to the mobile operator or back to the application     |
| `report_status`   | char(1)     | `P` pending, `S` successful, `F` failed delivery report         |
| `report_id`       | uuid        | ID of the delivery receipt                                      |
| `report_content`  | text        | Text of the delivery report                                     |

Example queries are in [db/sample-queries.sql](db/sample-queries.sql).

## Requirements

- PostgreSQL 13 or later
- Java 21
- Maven 3.9

## Setup

```sh
psql -U postgres -h localhost -c "CREATE DATABASE message_workflow;"
psql -U postgres -h localhost -d message_workflow -f db/schema.sql
```

The Java tools connect to `jdbc:postgresql://localhost:5432/message_workflow`
as `postgres` / `postgres` by default. Override with environment variables:

| Variable      | Default                                               |
|---------------|-------------------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/message_workflow`   |
| `DB_USER`     | `postgres`                                            |
| `DB_PASSWORD` | `postgres`                                            |

## Usage

Fill the table with random messages (default 1000):

```sh
mvn -q compile exec:java "-Dexec.args=5000"
```

Print statistics in the console:

```sh
mvn -q compile exec:java "-Dexec.mainClass=com.example.messageworkflow.MessageStatistics"
```

Open the statistics website (http://localhost:8080, Ctrl+C to stop):

```sh
mvn -q compile exec:java "-Dexec.mainClass=com.example.messageworkflow.StatisticsWebApp"
```

The website has four pages, refreshing every 5 seconds:

- **Overview**: totals, enroute, pending, successful and failed messages
- **By operator**: the same figures for each mobile operator
- **By customer**: the same figures for each customer
- **By customer & operator**: the same figures for each customer and operator pair

Each page has a **Period** filter: last hour, last 4 hours, last 8 hours, today,
yesterday, this week or all.

Set the `PORT` environment variable to use a different port.

### Screenshots

The overview page, with about a million messages in the table:

![Dashboard overview page](docs/dashboard-overview.png)

The "By operator" page:

![Dashboard by mobile operator page](docs/dashboard-operators.png)
