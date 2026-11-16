-- core-service: the outbox is shared (core.outbox_messages, created by core/V1). Copies every row of this schema's
-- outbox, pending ones included, so the shared relay still publishes them; then drops the old table.

INSERT INTO core.outbox_messages (id, exchange, routing_key, payload, created_at, available_at, published_at, attempts, last_error)
SELECT id, exchange, routing_key, payload, created_at, available_at, published_at, attempts, last_error
FROM outbox_messages
ON CONFLICT (id) DO NOTHING;

DROP TABLE outbox_messages;
