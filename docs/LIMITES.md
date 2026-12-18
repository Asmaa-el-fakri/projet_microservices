# TicketFlow – Limites connues et perspectives

## Limites de sécurité

- **Appel interne avec le jeton du client** : booking-service transmet le jeton du client à payment-service. Payment-service ne peut donc pas distinguer un appel de booking d'un appel direct du client. La protection repose sur le Gateway, seule porte exposée. La vraie solution est un compte de service (client credentials) avec un rôle réservé à la création des paiements.
- **Documentation OpenAPI ouverte** : `/v3/api-docs` et `/swagger-ui` ne demandent pas de jeton. En production, la couper (`springdoc.api-docs.enabled=false`).
- **Paiement simulé** : `POST /api/v1/payments/{id}/simulate` est actif (`ticketflow.payments.simulation-enabled`). Il doit être désactivé en production (cahier des charges, section 7.2).
- **Comptes de démonstration** : mots de passe fictifs dans le realm Keycloak importé. Keycloak tourne en mode développement.
- **Limitation de débit** : non réalisée au Gateway.

## Limites fonctionnelles

- **Paiement tardif** : un paiement réussi après l'expiration d'une réservation n'est pas remboursé automatiquement. **Remboursement** et **annulation d'une réservation confirmée** (FR-012) ne sont pas réalisés ; seule l'annulation d'une réservation en attente l'est.
- **Notifications (FR-014)** : version minimale. Le service crée une notification **dans l'application** pour le client concerné (réservation, paiement, billets), avec idempotence et file d'échec. L'envoi par e-mail n'est pas réalisé : les événements ne contiennent pas d'adresse (minimisation des données), il faudrait retrouver l'e-mail dans customer-service par un appel interne authentifié. Pas de rappels avant l'événement, pas de préférences ni de désabonnement.
- **Assistant IA, serveur MCP et Telegram (FR-015 à FR-019, FR-024)** : non réalisés.
- **Rapports (FR-023)** et **liaison Telegram** : non réalisés.
- **Catégories de billets** : une seule catégorie de prix par événement.

## Limites techniques

- **Pas de « transactional outbox »** : si Kafka est arrêté au moment de la publication, la réservation reste valide et l'événement est perdu.
- **Compensation entre services** : si booking-service s'arrête entre la création du paiement et l'enregistrement du `paymentId`, la réservation reste en attente jusqu'à son expiration.
- **Une instance par service**, un seul broker Kafka sans réplication, une seule base PostgreSQL : aucune haute disponibilité.
- **Tests** : tests unitaires et de contexte ; pas de tests d'intégration avec de vraies bases et un vrai Kafka (Testcontainers).

## Perspectives

1. Compte de service pour les appels internes ; suppression de la transmission du jeton du client.
2. Outbox transactionnelle pour la publication des événements.
3. Notification par e-mail (adaptateur SMTP, adresse retrouvée par un appel interne à customer-service), rappels et préférences.
4. Remboursement et annulation d'une réservation confirmée, avec annulation des billets.
5. Assistant conversationnel : serveur MCP avec outils publics en lecture, adaptateur LLM interchangeable, Telegram.
6. Tests d'intégration (Testcontainers) et intégration continue.