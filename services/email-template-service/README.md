# Email Template Function

Invoke `renderEmailTemplate` with `templateType`, `recipientName`, `locale`,
and a map of validated template variables. It returns `subject`, `htmlBody`,
and `plainTextBody`. Notification Service remains responsible for delivery.

`ORGANIZER_APPROVED` requires the `organizationName` variable and tells the
organizer that their request was approved and they can create events.

HTTP adapter: `POST /internal/functions/email-template/render` with
`X-Internal-API-Key`. Configure `EMAIL_TEMPLATE_INTERNAL_API_KEY`; default
port is `8104`. No SMTP integration or delivery credentials are used.
