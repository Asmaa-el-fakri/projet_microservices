# TicketFlow – Limites connues et perspectives

## Limites de sécurité

- **Appel interne avec le jeton du client** : booking-service transmet le jeton du client à payment-service. Payment-service ne peut donc pas distinguer un appel de booking d'un appel direct du client. La protection repose sur le Gateway, seule porte exposée. La vraie solution est un compte de service (client credentials) avec un rôle réservé à la création des paiements.
- **Documentation OpenAPI ouverte** : `/v3/api-docs` et `/swagger-ui` ne demandent pas de jeton. En production, la couper (`springdoc.api-docs.enabled=false`).
- **Paiement simulé** : `POST /api/v1/payments/{id}/simulate` est actif (`ticketflow.payments.simulation-enabled`). Il doit être désactivé en production (cahier des charges, section 7.2).
- **Comptes et clés de démonstration** : mots de passe fictifs dans le realm Keycloak importé, clé du serveur MCP (`demo-mcp-key`) et secret du webhook Telegram (`demo-telegram-secret`) par défaut dans le Compose. Keycloak tourne en mode développement. Hors démonstration, les remplacer par des valeurs dans `infra/.env` (jamais dans le dépôt) ou dans un gestionnaire de secrets.
- **Clé du serveur MCP statique** : une clé partagée dans l'en-tête `X-API-Key`, pas d'authentification par jeton de service. Le serveur n'est pas exposé par le Gateway et son port n'est publié que sur `127.0.0.1`.
- **Limitation de débit** : non réalisée au Gateway ni sur le webhook Telegram.

## Limites fonctionnelles

- - **Annulation et remboursement (FR-012)** : un client peut annuler une réservation confirmée jusqu'à 48 heures avant l'événement (`ticketflow.bookings.refund-deadline`). Ses places sont rendues, ses billets non utilisés sont annulés et un remboursement intégral est demandé à payment-service par un événement Kafka (`RefundRequested`). Un paiement réussi après l'expiration d'une réservation est remboursé de la même façon. Limites : remboursement intégral seulement (pas de règle partielle ni par catégorie de billet) ; remboursement simulé, sans prestataire réel ; il est asynchrone et, sans outbox, une demande publiée pendant une panne de Kafka est perdue ; un billet déjà utilisé n'est pas annulé.
- **Notifications (FR-014)** : version minimale. Le service crée une notification **dans l'application** pour le client concerné (réservation, paiement, billets), avec idempotence et file d'échec. L'envoi par e-mail n'est pas réalisé : les événements ne contiennent pas d'adresse (minimisation des données), il faudrait retrouver l'e-mail dans customer-service par un appel interne authentifié. Pas de rappels avant l'événement, pas de préférences ni de désabonnement.
- **Assistant (FR-015, FR-018, FR-019, FR-024)** : version minimale. Il répond aux questions sur le **catalogue public** (recherche, détail) en français et en anglais, refuse de réserver, payer ou annuler, et ne garde en mémoire que les identifiants de la dernière liste (30 minutes, effacement par `/reset`).
    - **Modèle de langage** : un modèle local à règles, sans clé ni réseau. Aucun fournisseur LLM cloud n'est branché : l'interface `AssistantModel` permet de le faire, mais cela n'a pas été réalisé ni testé.
    - **Telegram** : le webhook est vérifié (secret, déduplication, taille bornée, messages non texte, groupes et robots ignorés) et testé par `curl` et par `scripts/demo.sh`. Il n'a **pas été testé avec un vrai bot Telegram**, qui demande une adresse HTTPS publique et l'appel à `setWebhook`.
    - **Assistant personnel (FR-016) et liaison de compte (FR-017)** : non réalisés. Les demandes sur les réservations, billets ou paiements d'un client sont renvoyées vers l'application. Les outils MCP `get_my_bookings` et `get_booking_status` n'existent pas.
    - La mémoire de conversation et la déduplication des mises à jour sont **en mémoire vive** : elles se perdent au redémarrage du service.
- **Serveur MCP** : sous-ensemble du protocole en Streamable HTTP (`initialize`, `ping`, `tools/list`, `tools/call`), écrit sans bibliothèque. Pas de sessions, pas de flux SSE.
- **Rapports (FR-023)** : non réalisés.
- **Catégories de billets** : une seule catégorie de prix par événement.

## Limites techniques

- **Pas de « transactional outbox »** : si Kafka est arrêté au moment de la publication, la réservation reste valide et l'événement est perdu.
- **Compensation entre services** : si booking-service s'arrête entre la création du paiement et l'enregistrement du `paymentId`, la réservation reste en attente jusqu'à son expiration.
- **Une instance par service**, un seul broker Kafka sans réplication, une seule base PostgreSQL : aucune haute disponibilité.
- **Tests** : tests unitaires et de contexte, plus le scénario de bout en bout `scripts/demo.sh` sur la pile Docker. Pas de tests d'intégration automatisés avec de vraies bases et un vrai Kafka (Testcontainers).

## Perspectives

1. Compte de service pour les appels internes ; suppression de la transmission du jeton du client ; authentification du serveur MCP par jeton de service.
2. Outbox transactionnelle pour la publication des événements.
3. Notification par e-mail (adaptateur SMTP, adresse retrouvée par un appel interne à customer-service), rappels et préférences.
4. Remboursements partiels et règles d'annulation par catégorie de billet ; outbox pour ne jamais perdre une demande de remboursement.
5. Assistant : adaptateur vers un fournisseur LLM cloud, liaison de compte Telegram par code à usage unique, outils MCP en lecture sur les réservations du client lié, mémoire persistante avec durée de conservation.
6. Tests d'intégration (Testcontainers) et intégration continue.
7. - **Audit** : les lignes d'audit ne sont que dans les journaux des conteneurs : pas de stockage durable ni d'agrégation centrale. Une requête refusée par les règles d'URL de Spring Security (jeton absent, rôle insuffisant) n'arrive pas jusqu'au filtre d'audit ; seules les opérations qui ont passé ces règles, et les refus décidés plus loin, sont journalisés. Seuls event-service, customer-service et ticket-service sont audités. L'identifiant de corrélation n'est pas propagé par le Gateway entre les services.