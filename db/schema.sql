-- Schema for the message_workflow table (PostgreSQL 13 or later).
--
-- Create the database first, then run this file against it:
--   psql -U postgres -h localhost -c "CREATE DATABASE message_workflow;"
--   psql -U postgres -h localhost -d message_workflow -f db/schema.sql

CREATE TABLE message_workflow (
    -- Unique message ID (generated if not supplied)
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),

    -- When the message was created
    "timestamp"     timestamptz NOT NULL DEFAULT now(),

    -- AO = application originated, MO = mobile originated
    type            char(2)     NOT NULL CHECK (type IN ('AO', 'MO')),

    -- From: customer name
    source          text        NOT NULL,

    -- To: telephone number
    destination     text        NOT NULL,

    -- Mobile operator, e.g. Vodafone, O2, Tesco Mobile
    mobile_operator text,

    -- The message text
    content         text,

    -- Passed on to the mobile operator, or back to the application
    enroute         boolean     NOT NULL DEFAULT false,

    -- P = pending report, S = successful delivery report, F = failed delivery report
    report_status   char(1)     NOT NULL DEFAULT 'P' CHECK (report_status IN ('P', 'S', 'F')),

    -- ID of the delivery receipt (set once a report is received)
    report_id       uuid        UNIQUE,

    -- The text of the delivery report
    report_content  text
);

-- Speeds up the statistics dashboard. Every dashboard query filters on "timestamp"
-- (the Period dropdown) and only reads the INCLUDEd columns, so Postgres can answer
-- from this index alone without reading the table (an index-only scan).
CREATE INDEX message_workflow_timestamp_idx
    ON message_workflow ("timestamp")
    INCLUDE (type, enroute, report_status, source, mobile_operator);

COMMENT ON TABLE  message_workflow                IS 'Messages passing between applications and mobile operators, with their delivery reports';
COMMENT ON COLUMN message_workflow.type            IS 'AO = application originated, MO = mobile originated';
COMMENT ON COLUMN message_workflow.source          IS 'Customer name';
COMMENT ON COLUMN message_workflow.destination     IS 'Telephone number';
COMMENT ON COLUMN message_workflow.enroute         IS 'Passed on to the mobile operator or back to the application';
COMMENT ON COLUMN message_workflow.report_status   IS 'P = pending, S = successful, F = failed';
COMMENT ON COLUMN message_workflow.report_id       IS 'ID of the delivery receipt';
COMMENT ON COLUMN message_workflow.report_content  IS 'Text of the delivery report';
