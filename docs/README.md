# TicketFlow – Projet Microservices

Plateforme de billetterie en microservices (Spring Boot 4, Spring Cloud, Kafka, Keycloak, Angular, Docker),
réalisée pour la matière Architecture microservices (2026/2027) d'après le cahier des charges TicketFlow.

## Membres de l'équipe

- El Fakri Asmaa
- Faten Karkouri
- Nada Chirifi
- Aya Moufti
- Saad Ouguoujil

## Architecture

```
Angular (:4200) ──► API Gateway (:8080) ──► customer, event, booking, payment, ticket, notification
                         │                          │                    │
                    Keycloak (:8180)         PostgreSQL (une base par service)   Kafka (événements)
Config Server (:8888, dépôt ticketflow-config) · Eureka (:8761)
```

| Service | Port | Rôle |
|---|---|---|
| web (nginx) | 4200 | Application Angular : catalogue, réservation, billets, notifications, espace organisateur |
| gateway-api | 8080 | Point d'entrée, validation du jeton, routes `/api/v1/...` |
| config-server | 8888 | Configuration centralisée (dépôt GitHub `ticketflow-config`) |
| discovery-serveur | 8761 | Registre Eureka |
| customer-service | 8081 | Comptes et profils clients |
| event-service | 8082 | Catalogue d'événements, gestion par les organisateurs |
| booking-service | 8083 | Réservations : prix figé, capacité atomique, expiration, idempotence, annulation |
| payment-service | 8084 | Paiement simulé |
| notification-service | 8085 | Notifications du client, créées à partir des événements Kafka |
| ticket-service | 8086 | Un billet par place, code de contrôle |
| keycloak | 8180 | Identité et rôles (CLIENT, ORGANIZER, ADMIN) |
| postgres | 5432 | Bases `customer_db`, `event_db`, `booking_db`, `payment_db`, `ticket_db`, `notification_db` |
| kafka | 9092 | Événements de domaine (voir `docs/EVENTS.md`) |

## Lancer le projet (Docker)

Prérequis : Docker Desktop. Le dépôt de configuration `ticketflow-config` doit être lisible par le Config Server.
S'il est privé, crée `infra/.env` (ignoré par Git) avec `CONFIG_GIT_URI=https://UTILISATEUR:JETON@github.com/Asmaa-el-fakri/ticketflow-config.git`.

```bash
docker compose -f infra/docker-compose.yml build      # première fois : plusieurs minutes
docker compose -f infra/docker-compose.yml up -d
```

Le démarrage complet prend 3 à 5 minutes. Vérifier ensuite `http://localhost:8761` (tous les services UP),
puis ouvrir `http://localhost:4200`.

Arrêter : `docker compose -f infra/docker-compose.yml down` (les données PostgreSQL sont conservées).

## Comptes de démonstration (fictifs)

| Rôle | Compte | Mot de passe |
|---|---|---|
| Client | `client1`, `client2` | `client123`, `client223` |
| Organisateur | `organizer1`, `organizer2` | `organizer123`, `organizer223` |
| Administrateur | `admin1` | `admin123` |

Les mots de passe PostgreSQL et Keycloak par défaut sont ceux de démonstration, à changer hors démonstration.

## Scénario de démonstration

`bash scripts/demo.sh` (Git Bash, pile démarrée) enchaîne : catalogue, réservation payante, paiement simulé,
confirmation et billets par Kafka, annulation, idempotence, notifications, isolation entre clients, contrôle
à l'entrée. Le script affiche une ligne par contrôle et un résultat final.

Dans l'application (`http://localhost:4200`, compte `client1`) : choisir un événement, **Réserver**,
**Payer (démo)** dans « Mes réservations », puis consulter « Mes billets » et « Notifications ».

Pour créer des événements de test : `bash scripts/seed-events.sh`.

## Documentation

- `docs/ARCHITECTURE.md` : architecture réalisée, règles métier, sécurité
- `docs/EVENTS.md` : contrat des événements Kafka
- `docs/LIMITES.md` : limites connues et perspectives
- Documentation OpenAPI de chaque service : `http://localhost:<port>/swagger-ui/index.html`

## Tests

```bash
./mvnw -B -ntp clean verify
```
Sous Windows : `mvnw.cmd -B -ntp clean verify`. Chaque service a ses propres tests unitaires et un test de contexte.

## Lancer un service depuis l'IDE

Démarrer dans cet ordre : Config Server (variable `CONFIG_GIT_URI`), Eureka, puis les services
(variable `SPRING_DATASOURCE_PASSWORD` pour ceux qui ont une base), enfin le Gateway.
PostgreSQL, Kafka et Keycloak restent dans Docker (`docker compose -f infra/docker-compose.yml up -d postgres kafka keycloak`).

## Branches et rendus

- `main` : version du projet ; `develop` : intégration ; `feature/...` : une branche par fonctionnalité,
  fusionnée par pull request vers `develop`.
- Étiquettes des travaux pratiques rendus : `tp1-rendu` à `tp6-rendu` (ne jamais les déplacer).