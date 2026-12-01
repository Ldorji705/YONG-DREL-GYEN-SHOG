
INSERT INTO payment_outbox
(id, payment_id, event_type, payload, published, created_at)
VALUES (
  UNHEX(REPLACE('5500a1b9-5d33-4104-a3a3-4596bfaee87c', '-', '')),
  UNHEX(REPLACE('98a145e0-66e4-4799-b4de-8e1cc4c366cc', '-', '')),
  'payment.confirmed',
  '{"eventId":"84d0df83-ec9d-4e62-a7d0-a0ed47b74753","paymentId":"98a145e0-66e4-4799-b4de-8e1cc4c366cc","orderId":"f146b9fe-bf7f-4e89-a80d-fb8131921e4c","lotteryEventId":"8c6f4578-4dc0-4907-b8cf-96ec6e1c1f91","userId":"984994a5-215f-48cf-ac98-50fbd30dc2e5","quantity":3,"confirmedAt":"2026-11-18T12:47:22.865165Z"}',
  0,
  NOW(6)
);
