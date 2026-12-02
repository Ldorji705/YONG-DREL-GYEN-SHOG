# Payment QR Function

Invoke the `generatePaymentQr` Spring Cloud Function with JSON containing
`tenantId`, `organizerId`, `orderId`, `amount`, `currency`, and `reference`.
It returns a PNG data URI, QR payload, destination name, instructions, and
order reference. The function retrieves order totals and payment destinations
from trusted internal services; client bank details are never accepted.

HTTP adapter: `POST /internal/functions/payment-qr` with JSON and
`X-Internal-API-Key`. Configure `PAYMENT_QR_INTERNAL_API_KEY`, order/tenant
service URLs, and their internal API keys. Default port: `8102`.

The function retrieves trusted order totals and tenant payment details and
fails closed if either service is unavailable. This generic manual-transfer
payload does not claim compatibility with any bank-specific protocol.
