# TicketFlow – Architecture réalisée

## Vue d'ensemble

```
Angular (nginx :4200)                       Telegram Bot API
        │  HTTPS/JSON, jeton Keycloak              │  webhook (secret Telegram)
        ▼                                          ▼
API Gateway :8080  ── /api/v1/... réécrit vers /api/... ; filtre les routes internes
        │  lb:// via Eureka
        ├── customer-service :8081   comptes et profils          (customer_db)
        ├── event-service    :8082   catalogue, capacité         (event_db)
        ├── booking-service  :8083   réservations, capacité      (booking_db)
        │        └── Feign (jeton du client) ──► payment-service :8084   (payment_db)
        ├── ticket-service   :8086   billets                     (ticket_db)
        ├── notification-service :8085  notifications du client  (notification_db)
        └── ai-assistant-service :8088  assistant (web et Telegram)
                 └── client MCP ──► mcp-tool-server :8087 ──► event-service (API publique)

Kafka :9092 (hôte) / :19092 (réseau Docker) : événements de domaine
Keycloak :8180 : identité, rôles CLIENT, ORGANIZER, ADMIN
Config Server :8888 : configuration non secrète (dépôt GitHub ticketflow-config)
Eureka :8761 : registre de services
PostgreSQL :5432 : une base par service
```

## Responsabilités

| Service | Responsabilité | Données propres |
|---|---|---|
| gateway-api | point d'entrée, validation du jeton, règles par route, CORS, versionnage `/api/v1`, webhook Telegram sans jeton | aucune |
| customer-service | profil client, fermeture de compte | `customer_db` |
| event-service | catalogue (recherche, filtres), gestion par les organisateurs | `event_db` |
| booking-service | réservation, prix figé, capacité atomique, expiration, idempotence, annulation | `booking_db` (`bookings`, `event_stock`) |
| payment-service | paiement simulé (réussite, échec, annulation) | `payment_db` |
| ticket-service | un billet par place, code imprévisible, contrôle à l'entrée | `ticket_db` |
| notification-service | notification dans l'application pour chaque événement utile (idempotent par `eventId`), file d'échec | `notification_db` |
| mcp-tool-server | outils MCP en lecture sur le catalogue public, schémas stricts, clé de service | aucune |
| ai-assistant-service | orchestration de l'assistant : modèle interchangeable, client MCP, webhook Telegram, canal web, mémoire temporaire | aucune (mémoire vive, 30 minutes) |

Aucune jointure entre bases : les services se parlent par API REST (OpenFeign, MCP) ou par événements Kafka.

## Communication

- **Synchrone (OpenFeign)** : booking-service appelle event-service (prix, capacité) et payment-service (création et annulation d'un paiement), avec délais et circuit breaker (Resilience4j). Le jeton du client est transmis en paramètre, car le circuit breaker exécute l'appel dans un autre thread.
- **Asynchrone (Kafka)** : voir `docs/EVENTS.md`. Les événements partent après le commit de la base ; les consommateurs sont idempotents. Booking-service consomme les paiements, ticket-service consomme les réservations confirmées, notification-service consomme tous les événements de domaine.
- **Assistant (MCP)** : l'assistant appelle le serveur d'outils en JSON-RPC 2.0 sur HTTP (Streamable HTTP), avec une clé de service.

## Règles métier clés

- **Prix figé** : copié depuis event-service à la création de la réservation.
- **Capacité atomique** : une requête `UPDATE` conditionnelle sur `event_stock` ; si elle ne modifie aucune ligne, la réponse est `409`.
- **Expiration** : une réservation en attente de paiement expire après 15 minutes (configurable) ; ses places sont rendues.
- **Idempotence** : l'en-tête `Idempotency-Key` renvoie la même réservation si la requête est rejouée.
- **Un billet par place**, avec un code de 192 bits aléatoires ; un client ne voit que ses billets (404 sinon).
- **Notifications** : une notification par événement utile et par client ; le texte ne contient ni code de billet ni adresse e-mail ; un message invalide part dans `ticketflow.notification.dlt`.
- **Annulation et remboursement** : une réservation confirmée s'annule jusqu'à 48 heures avant l'événement ; booking-service rend les places et demande le remboursement par Kafka, payment-service passe le paiement à `REFUNDED`, ticket-service annule les billets valides, notification-service prévient le client. Un paiement tardif est remboursé automatiquement.
## Assistant conversationnel

Flux d'un message Telegram :

1. Telegram envoie une mise à jour à `POST /webhooks/telegram` (Gateway, sans jeton Keycloak).
2. ai-assistant-service vérifie le **secret du webhook** (comparaison en temps constant), borne la taille du corps, **déduplique** l'`update_id`, ignore les groupes, les robots et les mises à jour sans message, et répond aux messages non texte par un texte contrôlé.
3. Le **modèle** analyse le message (langue détectée) et **propose** soit une réponse directe, soit un appel d'outil.
4. L'**application** valide la proposition : seuls `search_public_events` et `get_public_event` figurent dans la liste blanche. Elle les exécute par le client MCP.
5. Le serveur MCP valide strictement les arguments (types, longueurs, caractères autorisés, aucun argument inconnu, aucun `customerId` fourni par le modèle), appelle l'API publique d'event-service et ne renvoie que des champs publics d'événements **publiés**.
6. Le modèle rédige la réponse, renvoyée dans la réponse HTTP du webhook (`sendMessage`).

Le modèle de langage n'a **aucun accès réseau** : il ne voit ni les services, ni les bases, ni Kafka, ni Eureka. Les demandes de réservation, de paiement ou d'annulation reçoivent un refus et un renvoi vers l'application (FR-018). Le canal web (`/api/v1/assistant/chat`) exige un jeton Keycloak ; la conversation est identifiée par une **empreinte** (SHA-256) du canal et de l'identifiant, jamais par l'identifiant brut. La mémoire ne garde que les identifiants de la dernière liste, 30 minutes ; `/reset` l'efface (FR-024). Le contenu des messages n'est jamais journalisé.

Variante Spring AI (`ASSISTANT_MODEL=ollama`) : à l'étape 3, c'est un modèle Ollama local qui propose les outils, via Spring AI. Le service reste décisionnaire : seuls trois outils en lecture existent (recherche et détail d'événement par le serveur MCP, « mes réservations » par booking-service avec le jeton du client, que le modèle ne voit jamais). Les demandes d'action sont refusées avant le modèle, le débit est limité par conversation (20 messages par minute), et le moteur à règles prend le relais si le modèle ne répond pas.
## Sécurité

- Jeton Keycloak (JWT) validé au Gateway **et** dans chaque service (défense en profondeur).
- Rôles lus dans `realm_access.roles`. L'identité vient toujours du jeton, jamais du corps de la requête.
- La création et l'annulation d'un paiement ne sont pas exposées par le Gateway ; le serveur MCP non plus.
- Serveur MCP : clé de service, requêtes avec en-tête `Origin` refusées (protection contre le DNS rebinding), port publié sur `127.0.0.1` seulement.
- Aucun secret dans le dépôt : mot de passe PostgreSQL, clé MCP et secret Telegram par variables d'environnement ; comptes de démonstration fictifs.

## Déploiement

`docker compose -f infra/docker-compose.yml up -d` démarre toute la pile (Config Server, Eureka, Gateway, services, Kafka, Keycloak, PostgreSQL, frontend). Les services Spring utilisent le profil `compose` (fichiers `*-compose.yml` de `ticketflow-config`). Scénario de démonstration : `bash scripts/demo.sh`.

## Audit et supervision

- **Audit (FR-020)** : event-service, customer-service et ticket-service journalisent chaque opération qui modifie des données, et le contrôle d'un billet, dans le journal `AUDIT` : `AUDIT time=… actor=<sub du jeton> roles=… action=<méthode> resource=<chemin> status=… correlationId=…`. Jamais de jeton, de corps de requête, de paramètre d'URL ni de code de billet (les segments de 24 caractères ou plus sont masqués). Consultation : `docker logs <service>` (par exemple `docker logs event-service | findstr AUDIT`).
- **Corrélation** : l'en-tête `X-Correlation-Id` est repris s'il est valide, sinon généré, et renvoyé dans la réponse.
- **Santé (FR-021)** : `/actuator/health` et `/actuator/info` sont publics et sans détail. Les détails de santé ne sont montrés qu'aux utilisateurs autorisés. Les routes internes du Gateway ne sont pas exposées. Le circuit breaker de booking-service reste lisible (`/actuator/circuitbreakers`) pour la démonstration de la résilience.