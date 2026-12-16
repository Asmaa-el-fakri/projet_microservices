#!/usr/bin/env bash
# Scénario de démonstration TicketFlow, de bout en bout : catalogue, réservation, paiement simulé,
# billets (Kafka), annulation, idempotence, isolation entre clients, contrôle à l'entrée.
# Usage (Git Bash, pile démarrée avec docker compose) : bash scripts/demo.sh
# Comptes de démonstration fictifs (realm Keycloak importé). Les jetons durent 5 minutes : le script
# les demande au début et dure moins d'une minute.

G=${G:-http://localhost:8080}
API="$G/api/v1"
KEYCLOAK=${KEYCLOAK:-http://localhost:8180}
EUREKA=${EUREKA:-http://localhost:8761}
J='Content-Type: application/json'
PASS=0
FAIL=0

token() {
  curl -s -X POST "$KEYCLOAK/realms/ticketflow/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=ticketflow-web -d username="$1" -d password="$2" \
    | sed -E 's/.*"access_token":"([^"]+)".*/\1/'
}
http() { curl -s -o /dev/null -w "%{http_code}" "$@"; }
section() { echo; echo "== $1"; }
ok() { PASS=$((PASS + 1)); echo "  OK     $1"; }
ko() { FAIL=$((FAIL + 1)); echo "  ECHEC  $1"; }
check() { if [ "$2" = "$3" ]; then ok "$1 ($3)"; else ko "$1 : attendu $2, obtenu $3"; fi; }
status_of() { sed -E 's/.*"status":"([A-Z_]+)".*/\1/'; }
id_of() { sed -E 's/^\{"id":([0-9]+),.*/\1/'; }

# Crée une réservation (réessaie si l'identifiant est déjà pris côté paiement). Renvoie la réponse JSON.
create_booking() { # idEvenement quantite cleIdempotence
  local r i
  for i in $(seq 1 20); do
    r=$(curl -s -X POST -H "$C1" -H "$J" -H "Idempotency-Key: $3" \
      --data "{\"eventId\":$1,\"quantity\":$2}" "$API/bookings")
    if echo "$r" | grep -q '"status":"\(PENDING_PAYMENT\|CONFIRMED\)"'; then echo "$r"; return; fi
  done
  echo "$r"
}
# Attend (20 s au plus) qu'une réservation atteigne un état. Renvoie l'état obtenu.
wait_booking() { # idReservation etatAttendu
  local i s
  for i in $(seq 1 20); do
    s=$(curl -s -H "$C1" "$API/bookings/$1" | status_of)
    if [ "$s" = "$2" ]; then echo "$s"; return; fi
    sleep 1
  done
  echo "$s"
}
# Attend (20 s au plus) que les billets d'une réservation existent. Renvoie leur nombre.
wait_tickets() { # idReservation nombreAttendu
  local i n
  for i in $(seq 1 20); do
    n=$(curl -s -H "$C1" "$API/tickets/booking/$1" | grep -o '"placeNumber"' | wc -l | tr -d ' ')
    if [ "$n" -ge "$2" ]; then echo "$n"; return; fi
    sleep 1
  done
  echo "$n"
}

section "0. Connexion (Keycloak)"
T1=$(token client1 client123)
T2=$(token client2 client223)
TO=$(token organizer1 organizer123)
for n in T1 T2 TO; do
  v=${!n}
  if [ "${#v}" -gt 1000 ]; then ok "jeton $n"; else ko "jeton $n introuvable (Keycloak démarré ? comptes présents ?)"; fi
done
if [ "$FAIL" -gt 0 ]; then echo; echo "Arrêt : sans jetons, la suite n'a pas de sens."; exit 1; fi
C1="Authorization: Bearer $T1"
C2="Authorization: Bearer $T2"
OT="Authorization: Bearer $TO"

section "1. Services enregistrés dans Eureka"
APPS=$(curl -s -H "Accept: application/json" "$EUREKA/eureka/apps")
for s in GATEWAY-API CUSTOMER-SERVICE EVENT-SERVICE BOOKING-SERVICE PAYMENT-SERVICE TICKET-SERVICE; do
  if echo "$APPS" | grep -q "\"app\":\"$s\""; then ok "$s"; else ko "$s absent d'Eureka"; fi
done

section "2. Catalogue public"
check "liste des événements" 200 "$(http "$API/events")"
check "détail de l'événement 2" 200 "$(http "$API/events/2")"

section "3. Réservation payante, paiement simulé, billets"
R=$(create_booking 2 2 "demo-a-$RANDOM$RANDOM")
BID=$(echo "$R" | id_of)
PID=$(echo "$R" | sed -E 's/.*"paymentId":([0-9]+).*/\1/')
check "réservation créée, en attente de paiement" PENDING_PAYMENT "$(echo "$R" | status_of)"
curl -s -o /dev/null -X POST -H "$C1" -H "$J" --data '{"outcome":"SUCCESS"}' "$API/payments/$PID/simulate"
check "réservation confirmée après le paiement (événement Kafka)" CONFIRMED "$(wait_booking "$BID" CONFIRMED)"
check "deux billets émis (événement Kafka)" 2 "$(wait_tickets "$BID" 2)"
TJ=$(curl -s -H "$C1" "$API/tickets/booking/$BID")
TID=$(echo "$TJ" | grep -o '"id":[0-9]*' | head -1 | cut -d: -f2)
CODE=$(echo "$TJ" | grep -o '"verificationCode":"[^"]*"' | head -1 | cut -d'"' -f4)

section "4. Idempotence et annulation par le client"
K="demo-b-$RANDOM$RANDOM"
R1=$(create_booking 2 1 "$K")
R2=$(create_booking 2 1 "$K")
ID1=$(echo "$R1" | id_of)
check "même clé d'idempotence : même réservation" "$ID1" "$(echo "$R2" | id_of)"
check "annulation d'une réservation en attente" CANCELLED \
  "$(curl -s -X POST -H "$C1" "$API/bookings/$ID1/cancel" | status_of)"
check "seconde annulation refusée" 409 "$(http -X POST -H "$C1" "$API/bookings/$ID1/cancel")"

section "5. Paiement échoué"
R=$(create_booking 2 1 "demo-c-$RANDOM$RANDOM")
FID=$(echo "$R" | id_of)
FPID=$(echo "$R" | sed -E 's/.*"paymentId":([0-9]+).*/\1/')
curl -s -o /dev/null -X POST -H "$C1" -H "$J" --data '{"outcome":"FAILURE"}' "$API/payments/$FPID/simulate"
check "réservation annulée après l'échec du paiement" CANCELLED "$(wait_booking "$FID" CANCELLED)"

section "6. Événement gratuit"
R=$(create_booking 1 1 "demo-d-$RANDOM$RANDOM")
GID=$(echo "$R" | id_of)
check "confirmée directement, sans paiement" CONFIRMED "$(echo "$R" | status_of)"
check "billet émis" 1 "$(wait_tickets "$GID" 1)"

section "7. Sécurité et isolation"
check "sans jeton" 401 "$(http "$API/bookings")"
check "client2 ne voit pas la réservation de client1" 404 "$(http -H "$C2" "$API/bookings/$BID")"
check "client2 ne voit pas le billet de client1" 404 "$(http -H "$C2" "$API/tickets/$TID")"
check "création de paiement non exposée par le Gateway" 404 \
  "$(http -X POST -H "$C1" -H "$J" --data '{"bookingId":1,"amount":1,"currency":"MAD"}' "$API/payments")"
check "un client ne peut pas créer d'événement" 403 "$(http -X POST -H "$C1" -H "$J" --data '{}' "$API/events")"
check "un client ne contrôle pas un billet" 403 "$(http -H "$C1" "$API/tickets/verify/$CODE")"
check "l'organisateur contrôle le billet" 200 "$(http -H "$OT" "$API/tickets/verify/$CODE")"
check "billet utilisé à l'entrée" 200 "$(http -X PATCH -H "$OT" "$API/tickets/$TID/use")"
check "billet déjà utilisé refusé" 409 "$(http -X PATCH -H "$OT" "$API/tickets/$TID/use")"
section "7b. Notifications (Kafka)"
wait_notification() { # idReservation typeEvenement : attend 20 s au plus
  local i
  for i in $(seq 1 20); do
    if curl -s -H "$C1" "$API/notifications" | grep -q "\"eventType\":\"$2\",\"bookingId\":$1,"; then echo found; return; fi
    sleep 1
  done
  echo missing
}
check "notification de confirmation reçue" found "$(wait_notification "$BID" BookingConfirmed)"
check "notification des billets reçue" found "$(wait_notification "$BID" TicketIssued)"
if curl -s -H "$C2" "$API/notifications" | grep -q "\"bookingId\":$BID,"; then
  ko "client2 voit une notification de client1"
else
  ok "client2 ne voit pas les notifications de client1"
fi
check "notifications sans jeton" 401 "$(http "$API/notifications")"
section "8. Documentation OpenAPI des services"
for p in 8081:customer 8082:event 8083:booking 8084:payment 8086:ticket; do
  check "OpenAPI ${p#*:}-service" 200 "$(http "http://localhost:${p%%:*}/v3/api-docs")"
done

echo
echo "Résultat : $PASS réussis, $FAIL échecs"
[ "$FAIL" -eq 0 ]