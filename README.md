# agentic-ai-human-in-loop
<img width="1935" height="812" alt="AgenticScope Refund Workflow" src="https://github.com/user-attachments/assets/081b6f11-030b-4232-979d-9f930be120b6" />
<img width="1937" height="812" alt="AgenticScope Refund Workflow Infographic" src="https://github.com/user-attachments/assets/4de57057-9b28-470f-90c2-fbae4cfe2bed" />

## Run the demo

Requires Java 21, Maven, and a MySQL database with the `orders`, `refund_policy`,
and `shipment_tracking` tables and demo data. Set `DB_USER`, `DB_PASSWORD`,
`OPENAI_API_KEY`, and optionally `DB_URL` (defaults to the local `javatechie` database).
Schema validation is the default; use `DB_DDL_AUTO=update` only to initialize a
disposable local demo database, then seed it with synthetic data.

Set distinct `SUPPORT_OPERATOR_TOKEN` and `SUPPORT_APPROVER_TOKEN` values (for
example, generate each separately with `openssl rand -hex 32`). Do not commit
credentials. Rotate any database password previously reused from the old demo
configuration; removing it from the current file does not remove Git history.

```sh
mvn spring-boot:run
```

This is a **local, trusted-operator demo**, not a customer-facing API. The app
binds to loopback by default. Use synthetic data because the read-only model
workflow sends prompts and selected order or shipping details to OpenAI. A
production deployment needs individual identity, resource-level access control,
TLS, an approval audit trail, and payment-provider reconciliation.

## Demo the human approval

1. Send a JSON body such as `{"message":"Can ORD-1005 be refunded?"}` in a
   `POST /api/ai-support/supervisor` request with the operator bearer token.
   The model can look up information, but it has no tools that write to the
   database. The standalone chat and order routes also accept POST bodies now.
2. With the operator bearer token, call
   `POST /api/ai-support/refunds/ORD-1005/preview`. Review the exact order,
   amount, and eligibility. An eligible preview includes a short-lived ticket
   tied to that order and its current values.
3. Only if the human reviewer approves, use the separate approver bearer token
   to send `{"decision":"APPROVE","ticket":"<ticket from the preview>"}` to
   `POST /api/ai-support/refunds/ORD-1005/approve`. To reject, do not submit
   approval. If a preview is stale or expired, request a fresh one.
4. A successful approval records the refund status in MySQL. It does **not**
   move money. Repeated approvals report `ALREADY_REFUNDED` without another
   state change.

`mvn test` runs the refund workflow and access-control tests with H2 and a dummy
model key. It does not need a running MySQL server or a live OpenAI call.
