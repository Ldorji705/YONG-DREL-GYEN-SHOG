# Notification Service

Set `EMAIL_TEMPLATE_FUNCTION_URL` (default `http://localhost:8104`) and
`EMAIL_TEMPLATE_INTERNAL_API_KEY` to match Email Template Service. Notification sends
`templateType`, recipient name/identifier, locale, and trusted variables, then
calls `POST /internal/functions/email-template/render`.

Template rendering failures fail the notification without delivery. Existing
event/template/channel uniqueness prevents redelivery from sending duplicates.
Auth publishes `OrganizerApproved` on `yongdrel.organizer.exchange` with routing key
`organizer.approved`; this service consumes it from
`yongdrel.notification.organizer-approved.queue` and renders the
`ORGANIZER_APPROVED` template. A concrete `NotificationStore` and
`NotificationDeliveryPort` adapter are not present, so durable notification
storage and actual email delivery remain integration blockers.
