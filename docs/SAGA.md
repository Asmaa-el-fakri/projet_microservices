# TicketFlow – Saga de réservation et idempotence

## Saga par chorégraphie

La réservation traverse plusieurs services qui ont chacun leur base de données. Il n'y a **pas de transaction distribuée** : c'est une **saga par chorégraphie**. Chaque service exécute une transaction locale, publie un événement (Kafka) ou répond à un appel (Feign), et prévoit une **compensation** si une étape suivante échoue. Il n'y a pas d'orchestrateur central : chaque service réagit aux événements des autres.

### Chemin nominal

| # | Service | Transaction locale | Suite |
|---|---|---|---|
| 1 | booking | prix figé (appel à event-service), places retenues (`event_stock`), réservation `PENDING_PAYMENT` | appel à payment-service |
| 2 | payment | paiement `PENDING` | `BookingCreated` publié |
| 3 | payment | `SUCCEEDED` (paiement simulé) | `PaymentSucceeded` |
| 4 | booking | réservation `CONFIRMED` | `BookingConfirmed` |
| 5 | ticket | un billet par place | `TicketIssued` |
| 6 | notification | notification dans l'application | — |

### Compensations

| Échec ou événement | Compensation | Service |
|---|---|---|
| Création du paiement impossible (409, 503) | réservation annulée, places rendues, clé d'idempotence libérée, aucun événement | booking |
| Paiement échoué ou annulé (`PaymentFailed`) | réservation `CANCELLED`, places rendues, `BookingCancelled` (`PAYMENT_FAILED`) | booking |
| Aucun paiement pendant 15 minutes | réservation `EXPIRED`, places rendues, `BookingCancelled` (`EXPIRED`) | booking |
| Annulation par le client, réservation en attente | paiement annulé d'abord (Feign), puis réservation annulée et places rendues | booking, payment |
| Annulation par le client, réservation confirmée (jusqu'à 48 h avant) | réservation annulée, places rendues, `BookingCancelled` puis `RefundRequested` : paiement `REFUNDED`, billets annulés | booking, payment, ticket |
| Paiement réussi après l'expiration ou l'annulation | `RefundRequested` (`LATE_PAYMENT`) : paiement `REFUNDED` | booking, payment |

### Pourquoi la chorégraphie
Peu de services, un flux linéaire et des événements déjà nécessaires pour les billets et les notifications. Un orchestrateur ajouterait un service et un point de défaillance. Contrepartie : le déroulement est réparti dans le code des services, d'où ce document.

## Idempotence

Kafka livre « au moins une fois » : tout message peut arriver deux fois, et un client peut rejouer une requête.

| Niveau | Mécanisme |
|---|---|
| Requête client | en-tête `Idempotency-Key` + index unique `(owner_id, idempotency_key)` : la même clé renvoie la même réservation, une clé réutilisée avec une autre requête donne `409` |
| booking, paiements reçus | un message pour une réservation qui n'est plus en attente est ignoré ; le `paymentId` doit correspondre |
| booking, annulation | une réservation déjà annulée est renvoyée telle quelle ; verrou optimiste (`@Version`) contre les écritures concurrentes |
| payment, remboursement | seul un paiement `SUCCEEDED` est remboursé ; un paiement déjà `REFUNDED` est ignoré ; la réservation et le client doivent correspondre |
| ticket | un billet ne peut être émis qu'une fois par réservation (`existsByBookingId`, contrainte `(booking_id, place_number)`) ; seuls les billets `VALID` sont annulés |
| notification | contrainte d'unicité sur `eventId` |
| Telegram | `update_id` déjà vu : acquitté sans réponse |

## Limites

- **Pas de « transactional outbox »** : si Kafka est arrêté quand un événement doit partir, l'événement est perdu (une demande de remboursement perdue laisse le paiement `SUCCEEDED`).
- **Fenêtre de panne** : si booking-service s'arrête entre la création du paiement et l'enregistrement du `paymentId`, la réservation reste sans paiement connu. Un paiement réussi **après** son expiration est remboursé ; un paiement réussi **avant** l'expiration est ignoré (la réservation expire sans remboursement automatique).
- Pas d'orchestrateur ni de tableau de bord des sagas en cours : le suivi se fait par les journaux et `docs/EVENTS.md`.