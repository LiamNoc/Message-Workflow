-- Example queries for the message_workflow table.

-- Insert a message (id, timestamp, enroute and report_status are filled in automatically)
INSERT INTO message_workflow (type, source, destination, mobile_operator, content)
VALUES ('AO', 'Acme Ltd', '+353871234567', 'Vodafone', 'Hello');

-- Mark a message as passed on to the operator
-- UPDATE message_workflow SET enroute = true WHERE id = '<message id>';

-- Record a successful delivery report
-- UPDATE message_workflow
--    SET report_status = 'S', report_id = gen_random_uuid(), report_content = 'Delivered'
--  WHERE id = '<message id>';

-- Overall statistics by message type
SELECT type,
       count(*)                                    AS total,
       count(*) FILTER (WHERE enroute)             AS enroute,
       count(*) FILTER (WHERE report_status = 'P') AS pending,
       count(*) FILTER (WHERE report_status = 'S') AS successful,
       count(*) FILTER (WHERE report_status = 'F') AS failed
FROM message_workflow
GROUP BY type
ORDER BY type;

-- Messages by mobile operator
SELECT mobile_operator, count(*) AS total,
       count(*) FILTER (WHERE report_status = 'F') AS failed
FROM message_workflow
GROUP BY mobile_operator
ORDER BY total DESC;

-- Messages by customer and mobile operator
SELECT source AS customer, mobile_operator, count(*) AS total
FROM message_workflow
GROUP BY source, mobile_operator
ORDER BY total DESC;
