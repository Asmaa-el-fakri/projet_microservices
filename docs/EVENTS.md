# TicketFlow – Contrat des événements Kafka

Ce document décrit les messages échangés entre services sur Kafka. Il suit les fiches Kafka du cours (topics `ticketflow.*`, message avec `eventId`, `eventType`, `version`, `occurredAt`, `data`).

Statuts : **implémenté** (déjà publié par le code), **prévu** (pas encore produit).

## Règles communes

- Un message est une chaîne JSON (clé et valeur en `String`). Le consommateur lit le JSON avec Jackson, sans dépendre des classes du producteur, et ignore les champs inconnus.
- Clé du message : l'identifiant de la réservation (`bookingId`, en texte). Tous les événements d'une même réservation arrivent dans l'ordre sur la même partition.
- Chaque topic a 3 partitions (configuration du broker).
- Livraison « au moins une fois » : un message peut arriver deux fois. **Tout consommateur est idempotent** : booking-service ignore un message pour une réservation qui n'est plus en attente, ticket-service n'émet pas deux fois les billets d'une même réservation, notification-service ne crée qu'une notification par `eventId` (contraintes d'unicité en base).
- Un message illisible ou qui viole le contrat est copié tel quel, avec sa clé, dans `ticketflow.notification.dlt` par notification-service, pour analyse.
- Un échec de Kafka ou d'un consommateur n'annule jamais une réservation ni un paiement (cahier des charges, section 3.8). Un événement est publié **après** le commit de la base.
- Évolution du schéma : on ajoute des champs, on n'en retire pas et on ne change pas leur sens. Un changement incompatible incrémente `version`.
- Données personnelles minimisées : jamais d'e-mail, de nom ni de téléphone dans un événement. Le client est désigné par `customerRef`, le `sub` du jeton Keycloak (identifiant opaque). Le code de contrôle d'un billet ne circule jamais dans un événement.

## Enveloppe commune

| Champ | Type | Description |
|---|---|---|
| `eventId` | texte (UUID) | identifiant unique du message, sert à dédoublonner |
| `eventType` | texte | nom de l'événement (`PaymentSucceeded`, …) |
| `version` | entier | version du schéma, `1` aujourd'hui |
| `occurredAt` | date UTC (ISO 8601) | moment du changement d'état |
| `aggregateId` | texte | identifiant de l'objet concerné (section 7.3 du cahier des charges) |
| `correlationId` | texte | `booking-<id>` : relie tous les événements d'une réservation |
| `data` | objet | contenu propre à chaque événement |

## Topics

| Topic | Producteur | Événement | Statut |
|---|---|---|---|
| `ticketflow.payment.succeeded` | payment-service | `PaymentSucceeded` | implémenté |
| `ticketflow.payment.failed` | payment-service | `PaymentFailed` | implémenté |
| `ticketflow.booking.created` | booking-service | `BookingCreated` | implémenté |
| `ticketflow.booking.confirmed` | booking-service | `BookingConfirmed` | implémenté |
| `ticketflow.booking.cancelled` | booking-service | `BookingCancelled` | implémenté |
| `ticketflow.ticket.issued` | ticket-service | `TicketIssued` | implémenté |
| `ticketflow.notification.dlt` | notification-service | messages invalides ou illisibles | implémenté |
| `ticketflow.payment.refunded` | payment-service | `PaymentRefunded` | implémenté |
| `ticketflow.payment.refund-requested` | booking-service | `RefundRequested` | implémenté |
## payment-service : `ticketflow.payment.succeeded` et `ticketflow.payment.failed`

| Événement | Quand | Contenu de `data` |
|---|---|---|
| `PaymentSucceeded` | le paiement passe en `SUCCEEDED` | `paymentId`, `bookingId`, `customerRef`, `amount`, `currency`, `reason` (vide) |
| `PaymentFailed` | le paiement passe en `FAILED` ou `CANCELLED` | `paymentId`, `bookingId`, `customerRef`, `amount`, `currency`, `reason` : `FAILURE` ou `CANCELLED` |

Exemple :

```json
{
  "eventId": "ac0a0b4d-6757-4d24-8e0a-05cd19826e5d",
  "eventType": "PaymentSucceeded",
  "version": 1,
  "occurredAt": "2026-11-10T08:08:16.050504500Z",
  "aggregateId": "3",
  "correlationId": "booking-9",
  "data": {
    "paymentId": 3,
    "bookingId": 9,
    "customerRef": "8f1c2a7e-0000-4000-8000-000000000001",
    "amount": 150.00,
    "currency": "MAD",
    "reason": null
  }
}
```

## booking-service : `ticketflow.booking.created`, `.confirmed` et `.cancelled`

Clé : `bookingId`. Booking consomme `ticketflow.payment.succeeded` (réservation `CONFIRMED`) et `ticketflow.payment.failed` (réservation `CANCELLED`), avec le groupe `booking-service`.

| Événement | Quand | Contenu de `data` |
|---|---|---|
| `BookingCreated` | la réservation payante est enregistrée et son paiement créé | `bookingId`, `catalogEventId`, `quantity`, `unitPrice`, `totalPrice`, `currency`, `customerRef` |
| `BookingConfirmed` | le paiement a réussi, ou l'événement est gratuit | `bookingId`, `catalogEventId`, `quantity`, `customerRef` |
| `BookingCancelled` | paiement échoué ou annulé, expiration, ou annulation par le client | `bookingId`, `reason`, `customerRef` |

Raisons de `BookingCancelled` : `PAYMENT_FAILED` (paiement échoué ou annulé), `EXPIRED` (aucun paiement pendant la durée de retenue, 15 minutes par défaut), `CUSTOMER` (annulation demandée par le client).

Précisions :

- `catalogEventId` est l'identifiant de l'événement du catalogue (event-service) : le nom `eventId` est déjà pris par l'enveloppe.
- `customerRef` est le `sub` du jeton Keycloak, comme pour payment-service. Booking ne connaît pas le `customerId` du customer-service.
- Une réservation dont la création du paiement échoue (409, 503) est annulée **sans événement** : aucun consommateur n'en a jamais entendu parler. Un événement gratuit n'émet que `BookingConfirmed`.
- Si Kafka est arrêté au moment de la publication, la réservation reste valide et l'événement est perdu (pas de « transactional outbox »).

## ticket-service : `ticketflow.ticket.issued`

ticket-service consomme `ticketflow.booking.confirmed` (groupe `ticket-service`) et crée **un billet par place**. Il publie **un seul** `TicketIssued` par réservation.

| Événement | Quand | Contenu de `data` |
|---|---|---|
| `TicketIssued` | les billets d'une réservation viennent d'être créés | `bookingId`, `catalogEventId`, `quantity`, `ticketIds`, `customerRef` |

Le code de contrôle des billets n'est jamais dans l'événement : il n'est visible que de son propriétaire, par l'API de ticket-service.

## notification-service : consommation et `ticketflow.notification.dlt`

notification-service consomme les six topics ci-dessus (groupe `notification-service`) et crée **une notification dans l'application** pour le client désigné par `data.customerRef`.

- Idempotent : une contrainte d'unicité sur `eventId` empêche deux notifications pour le même message.
- Un `eventType` sans notification associée est ignoré.
- Une enveloppe qui viole le contrat (`eventId`, `eventType`, `data` ou `customerRef` manquant) ou un message illisible est copié, avec sa clé, dans `ticketflow.notification.dlt`.
- Aucune adresse e-mail n'est utilisée : le texte des notifications ne contient ni code de billet ni donnée personnelle.

## Chaîne d'une réservation

```
booking-service  --(appel Feign, jeton du client)-->  payment-service    création du paiement
booking-service  --ticketflow.booking.created-->      notification-service
payment-service  --ticketflow.payment.succeeded-->    booking-service (réservation CONFIRMED), notification-service
payment-service  --ticketflow.payment.failed-->       booking-service (réservation CANCELLED), notification-service
booking-service  --ticketflow.booking.confirmed-->    ticket-service (émission des billets), notification-service
ticket-service   --ticketflow.ticket.issued-->        notification-service
booking-service  --ticketflow.booking.cancelled-->    notification-service
notification-service --ticketflow.notification.dlt--> (analyse des messages invalides)
```

## Adresses du broker

| Client | Adresse |
|---|---|
| Service lancé depuis IntelliJ (ta machine) | `localhost:9092` |
| Service ou commande dans Docker Compose | `kafka:19092` |

Conteneur : `kafka`, image `apache/kafka:4.0.0`.

## Annulation après paiement et remboursement (FR-012)

Quand un client annule une réservation **confirmée** (jusqu'à 48 heures avant l'événement, `ticketflow.bookings.refund-deadline`), ou quand un paiement réussit **après** l'expiration ou l'annulation de sa réservation :

1. booking-service publie `BookingCancelled` (raison `CUSTOMER`) **et**, si la réservation est payante, `RefundRequested` sur `ticketflow.payment.refund-requested`.
2. payment-service consomme `RefundRequested` (groupe `payment-service`) : le paiement passe de `SUCCEEDED` à `REFUNDED` (remboursement intégral, simulé) et `PaymentRefunded` est publié sur `ticketflow.payment.refunded`. Idempotent : un paiement déjà remboursé ou pas réussi ne change pas ; la réservation et le client doivent correspondre au paiement.
3. ticket-service consomme `BookingCancelled` (groupe `ticket-service`) : les billets `VALID` de la réservation passent à `CANCELLED` ; un billet `USED` est conservé.
4. notification-service consomme `PaymentRefunded` : notification « Remboursement effectué ».

| Événement | Topic | Producteur | Contenu de `data` |
|---|---|---|---|
| `RefundRequested` | `ticketflow.payment.refund-requested` | booking-service | `bookingId`, `paymentId`, `customerRef`, `reason` (`CUSTOMER` ou `LATE_PAYMENT`) |
| `PaymentRefunded` | `ticketflow.payment.refunded` | payment-service | `paymentId`, `bookingId`, `customerRef`, `amount`, `currency`, `reason` (vide) |

Limite : sans « transactional outbox », une demande de remboursement publiée pendant une panne de Kafka est perdue (la réservation est alors annulée mais le paiement reste `SUCCEEDED`).