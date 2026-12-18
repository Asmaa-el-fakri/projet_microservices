# TicketFlow – Architecture réalisée

## Vue d'ensemble

```
Angular (nginx :4200)
        │  HTTPS/JSON, jeton Keycloak (PKCE)
        ▼
API Gateway :8080  ── /api/v1/... réécrit vers /api/... ; filtre les routes internes
        │  lb:// via Eureka
        ├── customer-service :8081   comptes et profils          (customer_db)
        ├── event-service    :8082   catalogue, capacité         (event_db)
        ├── booking-service  :8083   réservations, capacité      (booking_db)
        │        └── Feign (jeton du client) ──► payment-service :8084   (payment_db)
        ├── ticket-service   :8086   billets                     (ticket_db)
        └── notification-service :8085  notifications du client  (notification_db)

Kafka :9092 (hôte) / :19092 (réseau Docker) : événements de domaine
Keycloak :8180 : identité, rôles CLIENT, ORGANIZER, ADMIN
Config Server :8888 : configuration non secrète (dépôt GitHub ticketflow-config)
Eureka :8761 : registre de services
PostgreSQL :5432 : une base par service
```

## Responsabilités

| Service | Responsabilité | Données propres |
|---|---|---|
| gateway-api | point d'entrée, validation du jeton, règles par route, CORS, versionnage `/api/v1` | aucune |
| customer-service | profil client, fermeture de compte | `customer_db` |
| event-service | catalogue (recherche, filtres), gestion par les organisateurs | `event_db` |
| booking-service | réservation, prix figé, capacité atomique, expiration, idempotence, annulation | `booking_db` (`bookings`, `event_stock`) |
| payment-service | paiement simulé (réussite, échec, annulation) | `payment_db` |
| ticket-service | un billet par place, code imprévisible, contrôle à l'entrée | `ticket_db` |
| notification-service | notification dans l'application pour chaque événement utile (idempotent par `eventId`), file d'échec | `notification_db` |

Aucune jointure entre bases : les services se parlent par API REST (OpenFeign) ou par événements Kafka.

## Communication

- **Synchrone (OpenFeign)** : booking-service appelle event-service (prix, capacité) et payment-service (création et annulation d'un paiement), avec délais et circuit breaker (Resilience4j). Le jeton du client est transmis en paramètre, car le circuit breaker exécute l'appel dans un autre thread.
- **Asynchrone (Kafka)** : voir `docs/EVENTS.md`. Les événements partent après le commit de la base ; les consommateurs sont idempotents. Booking-service consomme les paiements, ticket-service consomme les réservations confirmées, notification-service consomme tous les événements de domaine.

## Règles métier clés

- **Prix figé** : copié depuis event-service à la création de la réservation.
- **Capacité atomique** : une requête `UPDATE` conditionnelle sur `event_stock` ; si elle ne modifie aucune ligne, la réponse est `409`.
- **Expiration** : une réservation en attente de paiement expire après 15 minutes (configurable) ; ses places sont rendues.
- **Idempotence** : l'en-tête `Idempotency-Key` renvoie la même réservation si la requête est rejouée.
- **Un billet par place**, avec un code de 192 bits aléatoires ; un client ne voit que ses billets (404 sinon).
- **Notifications** : une notification par événement utile et par client ; le texte ne contient ni code de billet ni adresse e-mail ; un message invalide part dans `ticketflow.notification.dlt`.

## Sécurité

- Jeton Keycloak (JWT) validé au Gateway **et** dans chaque service (défense en profondeur).
- Rôles lus dans `realm_access.roles`. L'identité vient toujours du jeton, jamais du corps de la requête.
- La création et l'annulation d'un paiement ne sont pas exposées par le Gateway.
- Aucun secret dans le dépôt : mot de passe PostgreSQL par variable d'environnement, comptes de démonstration fictifs.

## Déploiement

`docker compose -f infra/docker-compose.yml up -d` démarre toute la pile (Config Server, Eureka, Gateway, services, Kafka, Keycloak, PostgreSQL, frontend). Les services Spring utilisent le profil `compose` (fichiers `*-compose.yml` de `ticketflow-config`). Scénario de démonstration : `bash scripts/demo.sh`.