# Notification Architecture
## DEGLOOR ONE v1.0

## Channels
- Push
- SMS for critical events where justified
- Email where justified
- WhatsApp later

## Event Examples
ORDER_CREATED, ORDER_CONFIRMED, PAYMENT_SUCCESS, DELIVERY_ASSIGNED, DELIVERY_PICKED_UP, DELIVERY_DELIVERED, SERVICE_ACCEPTED, JOB_APPLICATION_UPDATE.

## Rules
- Notification preferences must be respected.
- Avoid duplicate notifications.
- Critical transactional notifications should be retriable.
- Notification content must not expose unnecessary personal data.
