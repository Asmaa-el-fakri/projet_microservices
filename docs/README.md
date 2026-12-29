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
Angular (:4200) ──► API Gateway (:8080) ──► customer, event, booking, payment, ticket, notification, assistant
Telegram ─────────►      │                          │                    │
                    Keycloak (:8180)         PostgreSQL (une base par service)   Kafka (événements)
Config Server (:8888, dépôt ticketflow-config) · Eureka (:8761) · mcp-tool-server (:8087, interne)
```

| Service | Port | Rôle |
|---|---|---|
| web (nginx) | 4200 | Application Angular : catalogue, réservation, billets, notifications, assistant, espace organisateur |
| gateway-api | 8080 | Point d'entrée, validation du jeton, routes `/api/v1/...`, webhook Telegram |
| config-server | 8888 | Configuration centralisée (dépôt GitHub `ticketflow-config`) |
| discovery-serveur | 8761 | Registre Eureka |
| customer-service | 8081 | Comptes et profils clients |
| event-service | 8082 | Catalogue d'événements, gestion par les organisateurs |
| booking-service | 8083 | Réservations : prix figé, capacité atomique, expiration, idempotence, annulation |
| payment-service | 8084 | Paiement simulé |
| notification-service | 8085 | Notifications du client, créées à partir des événements Kafka |
| ticket-service | 8086 | Un billet par place, code de contrôle |
| mcp-tool-server | 8087 | Outils MCP en lecture sur le catalogue public (interne, jamais exposé par le Gateway) |
| ai-assistant-service | 8088 | Assistant : client MCP, modèle interchangeable, webhook Telegram, canal web |
| keycloak | 8180 | Identité et rôles (CLIENT, ORGANIZER, ADMIN) |
| postgres | 5432 | Bases `customer_db`, `event_db`, `booking_db`, `payment_db`, `ticket_db`, `notification_db` |
| kafka | 9092 | Événements de domaine (voir `docs/EVENTS.md`) |

## Lancer le projet (Docker)

Prérequis : Docker Desktop (6 Go de mémoire au moins). Le dépôt de configuration `ticketflow-config` doit être
lisible par le Config Server. S'il est privé, crée `infra/.env` (ignoré par Git) avec
`CONFIG_GIT_URI=https://UTILISATEUR:JETON@github.com/Asmaa-el-fakri/ticketflow-config.git`.

```bash
docker compose -f infra/docker-compose.yml build      # première fois : plusieurs dizaines de minutes
docker compose -f infra/docker-compose.yml up -d
```

Si le réseau coupe pendant la construction, relancer seulement le service en échec :
`docker compose -f infra/docker-compose.yml build <service>`.

Le démarrage complet prend 3 à 5 minutes. Vérifier ensuite `http://localhost:8761` (neuf services UP),
puis ouvrir `http://localhost:4200`. Arrêter : `docker compose -f infra/docker-compose.yml down`
(les données PostgreSQL sont conservées).

Variables facultatives, dans `infra/.env` : `POSTGRES_PASSWORD`, `KEYCLOAK_ADMIN_PASSWORD`, `MCP_API_KEY`
(clé du serveur MCP), `TELEGRAM_WEBHOOK_SECRET` (secret du webhook). Les valeurs par défaut sont des valeurs de
démonstration fictives.

## Comptes de démonstration (fictifs)

| Rôle | Compte | Mot de passe |
|---|---|---|
| Client | `client1`, `client2` | `client123`, `client223` |
| Organisateur | `organizer1`, `organizer2` | `organizer123`, `organizer223` |
| Administrateur | `admin1` | `admin123` |

## Scénario de démonstration

`bash scripts/demo.sh` (Git Bash, pile démarrée) attend que la pile soit prête, puis enchaîne : catalogue,
réservation payante, paiement simulé, confirmation et billets par Kafka, annulation, idempotence,
notifications, isolation entre clients, contrôle à l'entrée, outils MCP, webhook Telegram et canal web de
l'assistant. Le script affiche une ligne par contrôle et un résultat final.

Dans l'application (`http://localhost:4200`, compte `client1`) : choisir un événement, **Réserver**, **Payer (démo)**
dans « Mes réservations », puis consulter « Mes billets » et « Notifications ». La page « Assistant » répond aux
questions sur les événements publiés (« événements à Casablanca », « concerts gratuits », « détail 2 »).

Pour créer des événements de test : `bash scripts/seed-events.sh`.

### Tester l'assistant par Telegram, sans bot réel

Le webhook répond dans sa propre réponse HTTP : un `curl` suffit (secret par défaut `demo-telegram-secret`).
### Assistant avec un vrai modèle de langage (facultatif)

1. Installer Ollama (ollama.com), puis `ollama pull qwen2.5:3b`.
2. Créer `infra/.env` avec la ligne `ASSISTANT_MODEL=ollama`, puis `docker compose -f infra/docker-compose.yml up -d ai-assistant-service`.
3. Poser des questions dans la page « Assistant ». Sans Ollama, l'assistant utilise ses règles.
```bash
curl -s -X POST http://localhost:8080/webhooks/telegram \
  -H 'Content-Type: application/json' -H 'X-Telegram-Bot-Api-Secret-Token: demo-telegram-secret' \
  --data '{"update_id":1,"message":{"message_id":1,"from":{"id":5,"is_bot":false},"chat":{"id":555,"type":"private"},"date":1,"text":"evenements a Casablanca"}}'
```
Pour un vrai bot : exposer le Gateway en HTTPS, puis appeler `setWebhook` de l'API Telegram avec `url` et
`secret_token` (non testé dans ce projet, voir `docs/LIMITES.md`).

## Documentation

- `docs/ARCHITECTURE.md` : architecture réalisée, règles métier, assistant, sécurité
- `docs/EVENTS.md` : contrat des événements Kafka
- `docs/LIMITES.md` : limites connues et perspectives
- `docs/SAGA.md` : saga de réservation (chorégraphie, compensations) et idempotence
- Documentation OpenAPI de chaque service : `http://localhost:<port>/swagger-ui/index.html`

## Tests

```bash
./mvnw -B -ntp clean verify
```
Sous Windows : `mvnw.cmd -B -ntp clean verify`. Chaque service a ses propres tests unitaires et un test de contexte.

## Lancer un service depuis l'IDE

Démarrer dans cet ordre : Config Server (variable `CONFIG_GIT_URI`), Eureka, puis les services
(variable `SPRING_DATASOURCE_PASSWORD` pour ceux qui ont une base, `TICKETFLOW_MCP_API_KEY` pour le serveur MCP et
l'assistant), enfin le Gateway. PostgreSQL, Kafka et Keycloak restent dans Docker
(`docker compose -f infra/docker-compose.yml up -d postgres kafka keycloak`).

## Branches et rendus

- `main` : version du projet ; `develop` : intégration ; `feature/...` : une branche par fonctionnalité,
  fusionnée par pull request vers `develop`.
- Étiquettes des travaux pratiques rendus : `tp1-rendu` à `tp6-rendu` (ne jamais les déplacer).