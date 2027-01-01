# TicketFlow – Diagrammes de classes

Chaque service possède ses données : aucune clé étrangère entre services, seulement des **identifiants**
(`eventId`, `bookingId`, `paymentId`, `ownerId` = `sub` du jeton Keycloak).

## 1. Vue d'ensemble du modèle

```mermaid
classDiagram
direction LR
class Customer
class Event
class Booking
class EventStock
class Payment
class Ticket
class Notification
Booking ..> Event : eventId
Booking ..> Payment : paymentId
EventStock ..> Event : eventId
Payment ..> Booking : bookingId
Ticket ..> Booking : bookingId
Ticket ..> Event : catalogEventId
Notification ..> Booking : bookingId
Booking ..> Customer : ownerId (sub Keycloak)
Payment ..> Customer : ownerId
Ticket ..> Customer : ownerId
Notification ..> Customer : ownerId
```

## 2. booking-service

```mermaid
classDiagram
direction TB
class Booking {
  +Long id
  +String ownerId
  +Long eventId
  +int quantity
  +BigDecimal unitPrice
  +BigDecimal totalPrice
  +Long paymentId
  +BookingStatus status
  +Instant createdAt
  +String idempotencyKey
  +long version
  +applyPrice(BigDecimal)
  +attachPayment(Long)
  +confirm()
  +cancel()
  +expire()
  +cancelConfirmed()
}
class BookingStatus {
  <<enumeration>>
  PENDING_PAYMENT
  CONFIRMED
  CANCELLED
  EXPIRED
}
class EventStock {
  +Long eventId
  +int reserved
}
class BookingRequest {
  <<record DTO>>
  +Long eventId
  +int quantity
}
class BookingResponse {
  <<record DTO>>
  +Long id
  +Long eventId
  +int quantity
  +BigDecimal unitPrice
  +BigDecimal totalPrice
  +BookingStatus status
  +Long paymentId
  +Instant createdAt
  +from(Booking)$ BookingResponse
}
class EventView {
  <<Feign DTO>>
  +Long id
  +String title
  +Instant eventDate
  +BigDecimal price
  +int capacity
}
class PaymentCreateRequest {
  <<Feign DTO>>
  +Long bookingId
  +BigDecimal amount
  +String currency
}
class PaymentView {
  <<Feign DTO>>
  +Long id
  +String status
}
class BookingService
class BookingCancellationService
class BookingCanceller
class BookingExpirer
class BookingPaymentHandler
class SeatStockService
class EventClient {
  <<Feign>>
}
class PaymentClient {
  <<Feign>>
}
class BookingController
Booking --> BookingStatus
BookingController ..> BookingRequest
BookingController ..> BookingResponse
BookingController --> BookingService
BookingController --> BookingCancellationService
BookingService --> EventClient
BookingService --> PaymentClient
BookingService --> SeatStockService
BookingService ..> Booking
BookingCancellationService --> PaymentClient
BookingCancellationService --> EventClient
BookingCancellationService --> BookingCanceller
BookingCanceller ..> Booking
BookingCanceller --> SeatStockService
BookingExpirer ..> Booking
BookingPaymentHandler ..> Booking
SeatStockService ..> EventStock
EventClient ..> EventView
PaymentClient ..> PaymentCreateRequest
PaymentClient ..> PaymentView
```

## 3. payment-service

```mermaid
classDiagram
direction LR
class Payment {
  +Long id
  +Long bookingId
  +String ownerId
  +BigDecimal amount
  +String currency
  +PaymentStatus status
  +Instant createdAt
  +Instant updatedAt
  +succeed()
  +fail()
  +cancel()
  +refund()
}
class PaymentStatus {
  <<enumeration>>
  PENDING
  SUCCEEDED
  FAILED
  CANCELLED
  REFUNDED
}
class PaymentRequest {
  <<record DTO>>
  +Long bookingId
  +BigDecimal amount
  +String currency
}
class PaymentResponse {
  <<record DTO>>
  +Long id
  +Long bookingId
  +BigDecimal amount
  +String currency
  +PaymentStatus status
}
class SimulationRequest {
  <<record DTO>>
  +Outcome outcome
}
class PaymentEvent {
  <<Kafka event>>
  +String eventId
  +String eventType
  +Instant occurredAt
  +Data data
}
class PaymentService
class RefundRequestListener
class PaymentController
Payment --> PaymentStatus
PaymentController --> PaymentService
PaymentController ..> PaymentRequest
PaymentController ..> PaymentResponse
PaymentController ..> SimulationRequest
PaymentService ..> Payment
PaymentService ..> PaymentEvent
RefundRequestListener --> PaymentService
```

## 4. ticket-service et notification-service

```mermaid
classDiagram
direction LR
class Ticket {
  +Long id
  +Long bookingId
  +Long catalogEventId
  +String ownerId
  +int placeNumber
  +String verificationCode
  +TicketStatus status
  +Instant issuedAt
  +long version
  +use()
  +cancel()
}
class TicketStatus {
  <<enumeration>>
  VALID
  USED
  CANCELLED
}
class TicketResponse {
  <<record DTO>>
  +Long id
  +int placeNumber
  +TicketStatus status
  +String verificationCode
}
class TicketCheckResponse {
  <<record DTO>>
  +Long id
  +TicketStatus status
  +boolean valid
}
class TicketService
class BookingConfirmedListener
class BookingCancelledListener
class Notification {
  +Long id
  +String eventId
  +String eventType
  +String ownerId
  +Long bookingId
  +String title
  +String message
  +Instant createdAt
  +Instant readAt
  +markRead()
}
class NotificationResponse {
  <<record DTO>>
  +Long id
  +String title
  +String message
  +boolean read
}
class NotificationService
class NotificationListener
class NotificationTemplates
Ticket --> TicketStatus
TicketService ..> Ticket
TicketService ..> TicketResponse
TicketService ..> TicketCheckResponse
BookingConfirmedListener --> TicketService
BookingCancelledListener --> TicketService
NotificationListener --> NotificationService
NotificationService ..> Notification
NotificationService ..> NotificationTemplates
NotificationService ..> NotificationResponse
```

## 5. event-service et customer-service

```mermaid
classDiagram
direction LR
class Event {
  +Long id
  +String title
  +String summary
  +Instant eventDate
  +String city
  +String venue
  +String category
  +BigDecimal price
  +int capacity
  +EventStatus status
  +String organizerId
}
class EventStatus {
  <<enumeration>>
  DRAFT
  PUBLISHED
  CLOSED
  ARCHIVED
}
class EventRequest {
  <<record DTO>>
}
class EventResponse {
  <<record DTO>>
}
class Customer {
  +Long id
  +String firstName
  +String lastName
  +String email
  +String phone
  +String keycloakId
  +boolean closureRequested
  +Instant createdAt
}
Event --> EventStatus
EventRequest ..> Event
Event ..> EventResponse
```

## 6. Événements Kafka (enveloppe commune)

```mermaid
classDiagram
direction LR
class Enveloppe {
  +String eventId
  +String eventType
  +int version
  +Instant occurredAt
  +String aggregateId
  +String correlationId
  +Object data
}
class BookingCreated
class BookingConfirmed
class BookingCancelled
class RefundRequested
class PaymentSucceeded
class PaymentFailed
class PaymentRefunded
class TicketIssued
Enveloppe <|-- BookingCreated
Enveloppe <|-- BookingConfirmed
Enveloppe <|-- BookingCancelled
Enveloppe <|-- RefundRequested
Enveloppe <|-- PaymentSucceeded
Enveloppe <|-- PaymentFailed
Enveloppe <|-- PaymentRefunded
Enveloppe <|-- TicketIssued
```