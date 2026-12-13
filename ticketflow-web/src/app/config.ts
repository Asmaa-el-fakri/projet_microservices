export const API_BASE_URL = 'http://localhost:8080/api/v1';

// Mode démonstration : affiche les boutons de paiement simulé (à désactiver en production)
export const DEMO_PAYMENT = true;

// Keycloak (realm importé depuis infra/keycloak/ticketflow-realm.json)
export const KEYCLOAK_URL = 'http://localhost:8180';
export const KEYCLOAK_REALM = 'ticketflow';
export const KEYCLOAK_CLIENT_ID = 'ticketflow-web';
