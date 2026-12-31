#!/usr/bin/env bash
# Scénario de démonstration TicketFlow, de bout en bout : catalogue, réservation, paiement simulé,
# billets (Kafka), annulation, idempotence, notifications, isolation entre clients, contrôle à l'entrée,
# assistant (outils MCP, webhook Telegram, canal web).
# Usage (Git Bash, pile démarrée avec docker compose) : bash scripts/demo.sh
# Le script attend d'abord (4 minutes au plus) que tous les services soient enregistrés dans Eureka et
# que le Gateway route vers eux. Comptes et clés de démonstration fictifs (realm Keycloak importé,
# valeurs par défaut de infra/docker-compose.yml : MCP_API_KEY et TELEGRAM_WEBHOOK_SECRET).

G=${G:-http://localhost:8080}
API="$G/api/v1"
KEYCLOAK=${KEYCLOAK:-http://localhost:8180}
EUREKA=${EUREKA:-http://localhost:8761}
MCP=${MCP:-http://localhost:8087/mcp}
MCP_KEY=${MCP_API_KEY:-demo-mcp-key}
TG_SECRET=${TELEGRAM_WEBHOOK_SECRET:-demo-telegram-secret}
TG_BASE=$(( $(date +%s) * 100 ))
J='Content-Type: application/json'
SERVICES="GATEWAY-API CUSTOMER-SERVICE EVENT-SERVICE BOOKING-SERVICE PAYMENT-SERVICE TICKET-SERVICE NOTIFICATION-SERVICE MCP-TOOL-SERVER AI-ASSISTANT-SERVICE"
PASS=0
FAIL=0

token() {
  curl -gs -X POST "$KEYCLOAK/realms/ticketflow/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=ticketflow-web -d username="$1" -d password="$2" \
    | sed -E 's/.*"access_token":"([^"]+)".*/\1/'
}
# -g : les accolades et crochets d'un message d'erreur ne sont jamais lus comme plusieurs adresses
http() { curl -g -s -o /dev/null -w "%{http_code}" "$@"; }
section() { echo; echo "== $1"; }
ok() { PASS=$((PASS + 1)); echo "  OK     $1"; }
ko() { FAIL=$((FAIL + 1)); echo "  ECHEC  $1"; }
check() { if [ "$2" = "$3" ]; then ok "$1 ($3)"; else ko "$1 : attendu $2, obtenu $3"; fi; }
status_of() { sed -E 's/.*"status":"([A-Z_]+)".*/\1/'; }
id_of() { sed -E 's/^\{"id":([0-9]+),.*/\1/'; }
is_number() { case "$1" in ''|*[!0-9]*) return 1 ;; *) return 0 ;; esac; }

# Envoie une update Telegram privée (conversation 555) au webhook, par le Gateway, et affiche la réponse.
tg() { # numeroUpdate texte
  curl -gs -X POST -H "$J" -H "X-Telegram-Bot-Api-Secret-Token: $TG_SECRET" \
    --data "{\"update_id\":$1,\"message\":{\"message_id\":1,\"from\":{\"id\":55,\"is_bot\":false},\"chat\":{\"id\":555,\"type\":\"private\"},\"date\":1,\"text\":\"$2\"}}" \
    "$G/webhooks/telegram"
}
# Appelle directement le serveur d'outils MCP (publié sur 127.0.0.1 seulement) avec la clé de service.
mcp() { curl -gs -X POST -H "$J" -H "X-API-Key: $MCP_KEY" --data "$1" "$MCP"; }

# Attend (4 minutes au plus) que les services soient enregistrés dans Eureka.
wait_stack() {
  local i apps missing s
  for i in $(seq 1 48); do
    apps=$(curl -gs -H "Accept: application/json" "$EUREKA/eureka/apps")
    missing=""
    for s in $SERVICES; do
      echo "$apps" | grep -q "\"app\":\"$s\"" || missing="$missing $s"
    done
    [ -z "$missing" ] && return 0
    sleep 5
  done
  echo "  absents d'Eureka :$missing"
  return 1
}
# Attend (90 s au plus) que le Gateway route vers les services (il relit Eureka toutes les 30 s).
wait_routes() {
  local i t h e b k n w
  for i in $(seq 1 18); do
    t=$(token client1 client123)
    h="Authorization: Bearer $t"
    e=$(http "$API/events")
    b=$(http -H "$h" "$API/bookings")
    k=$(http -H "$h" "$API/tickets")
    n=$(http -H "$h" "$API/notifications")
    w=$(http -X POST -H "$J" -H "X-Telegram-Bot-Api-Secret-Token: $TG_SECRET" --data "{\"update_id\":$TG_BASE}" "$G/webhooks/telegram")
    [ "$e$b$k$n$w" = "200200200200200" ] && return 0
    sleep 5
  done
  echo "  codes obtenus : événements=$e réservations=$b billets=$k notifications=$n assistant=$w"
  return 1
}
# Crée une réservation (réessaie si l'identifiant est déjà pris côté paiement). Renvoie la réponse JSON.
create_booking() { # idEvenement quantite cleIdempotence
  local r i
  for i in $(seq 1 20); do
    r=$(curl -gs -X POST -H "$C1" -H "$J" -H "Idempotency-Key: $3" \
      --data "{\"eventId\":$1,\"quantity\":$2}" "$API/bookings")
    if echo "$r" | grep -q '"status":"\(PENDING_PAYMENT\|CONFIRMED\)"'; then echo "$r"; return; fi
  done
  echo "$r"
}
# Attend (20 s au plus) qu'une réservation atteigne un état. Renvoie l'état obtenu.
wait_booking() { # idReservation etatAttendu
  local i s
  for i in $(seq 1 20); do
    s=$(curl -gs -H "$C1" "$API/bookings/$1" | status_of)
    if [ "$s" = "$2" ]; then echo "$s"; return; fi
    sleep 1
  done
  echo "$s"
}
# Attend (20 s au plus) que les billets d'une réservation existent. Renvoie leur nombre.
wait_tickets() { # idReservation nombreAttendu
  local i n
  for i in $(seq 1 20); do
    n=$(curl -gs -H "$C1" "$API/tickets/booking/$1" | grep -o '"placeNumber"' | wc -l | tr -d ' ')
    if [ "$n" -ge "$2" ]; then echo "$n"; return; fi
    sleep 1
  done
  echo "$n"
}
# Attend (20 s au plus) qu'une notification existe pour une réservation et un type d'événement.
wait_notification() { # idReservation typeEvenement
  local i
  for i in $(seq 1 20); do
    if curl -gs -H "$C1" "$API/notifications" | grep -q "\"eventType\":\"$2\",\"bookingId\":$1,"; then
      echo found; return
    fi
    sleep 1
  done
  echo missing
}

section "0. Attente de la pile (4 minutes au plus)"
if wait_stack; then
  echo "  les 9 services sont enregistrés dans Eureka"
else
  echo "  Arrêt : la pile n'est pas prête. Voir : docker compose -f infra/docker-compose.yml ps"
  exit 1
fi
if wait_routes; then
  echo "  le Gateway route vers les services"
else
  echo "  Arrêt : le Gateway ne route pas encore vers tous les services (attendre 30 s et relancer)."
  exit 1
fi

section "0b. Connexion (Keycloak)"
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
APPS=$(curl -gs -H "Accept: application/json" "$EUREKA/eureka/apps")
for s in $SERVICES; do
  if echo "$APPS" | grep -q "\"app\":\"$s\""; then ok "$s"; else ko "$s absent d'Eureka"; fi
done

section "2. Catalogue public"
check "liste des événements" 200 "$(http "$API/events")"
check "détail de l'événement 2" 200 "$(http "$API/events/2")"

section "3. Réservation payante, paiement simulé, billets"
R=$(create_booking 2 2 "demo-a-$RANDOM$RANDOM")
BID=$(echo "$R" | id_of)
PID=$(echo "$R" | sed -E 's/.*"paymentId":([0-9]+).*/\1/')
if ! is_number "$BID" || ! is_number "$PID"; then
  ko "réservation payante non créée : $R"
  echo; echo "Arrêt : la suite dépend de cette réservation."
  echo "Résultat : $PASS réussis, $FAIL échecs"
  exit 1
fi
check "réservation créée, en attente de paiement" PENDING_PAYMENT "$(echo "$R" | status_of)"
curl -gs -o /dev/null -X POST -H "$C1" -H "$J" --data '{"outcome":"SUCCESS"}' "$API/payments/$PID/simulate"
check "réservation confirmée après le paiement (événement Kafka)" CONFIRMED "$(wait_booking "$BID" CONFIRMED)"
check "deux billets émis (événement Kafka)" 2 "$(wait_tickets "$BID" 2)"
TJ=$(curl -gs -H "$C1" "$API/tickets/booking/$BID")
TID=$(echo "$TJ" | grep -o '"id":[0-9]*' | head -1 | cut -d: -f2)
CODE=$(echo "$TJ" | grep -o '"verificationCode":"[^"]*"' | head -1 | cut -d'"' -f4)

section "4. Idempotence et annulation par le client"
K="demo-b-$RANDOM$RANDOM"
R1=$(create_booking 2 1 "$K")
R2=$(create_booking 2 1 "$K")
ID1=$(echo "$R1" | id_of)
check "même clé d'idempotence : même réservation" "$ID1" "$(echo "$R2" | id_of)"
check "annulation d'une réservation en attente" CANCELLED \
  "$(curl -gs -X POST -H "$C1" "$API/bookings/$ID1/cancel" | status_of)"
check "seconde annulation refusée" 409 "$(http -X POST -H "$C1" "$API/bookings/$ID1/cancel")"

section "5. Paiement échoué"
R=$(create_booking 2 1 "demo-c-$RANDOM$RANDOM")
FID=$(echo "$R" | id_of)
FPID=$(echo "$R" | sed -E 's/.*"paymentId":([0-9]+).*/\1/')
curl -gs -o /dev/null -X POST -H "$C1" -H "$J" --data '{"outcome":"FAILURE"}' "$API/payments/$FPID/simulate"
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
check "notification de confirmation reçue" found "$(wait_notification "$BID" BookingConfirmed)"
check "notification des billets reçue" found "$(wait_notification "$BID" TicketIssued)"
if curl -gs -H "$C2" "$API/notifications" | grep -q "\"bookingId\":$BID,"; then
  ko "client2 voit une notification de client1"
else
  ok "client2 ne voit pas les notifications de client1"
fi
check "notifications sans jeton" 401 "$(http "$API/notifications")"

section "7c. Assistant : outils MCP, webhook Telegram, canal web"
TOOLS=$(mcp '{"jsonrpc":"2.0","id":1,"method":"tools/list"}')
if echo "$TOOLS" | grep -q search_public_events && echo "$TOOLS" | grep -q get_public_event; then
  ok "outils MCP listés (recherche et détail, en lecture)"
else
  ko "outils MCP absents : ${TOOLS:0:120}"
fi
check "MCP sans clé de service" 401 "$(http -X POST -H "$J" --data '{"jsonrpc":"2.0","id":1,"method":"ping"}' "$MCP")"
check "MCP depuis un navigateur (en-tête Origin)" 403 \
  "$(http -X POST -H "$J" -H "X-API-Key: $MCP_KEY" -H "Origin: http://evil.example" --data '{"jsonrpc":"2.0","id":1,"method":"ping"}' "$MCP")"
R=$(mcp '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"search_public_events","arguments":{"customerId":1}}}')
if echo "$R" | grep -q '"isError":true'; then ok "MCP refuse un argument interdit (customerId)"; else ko "MCP a accepté customerId : ${R:0:120}"; fi
R=$(mcp '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_public_event","arguments":{"id":99999999}}}')
if echo "$R" | grep -q '"isError":true'; then ok "MCP : événement inconnu signalé comme erreur d'outil"; else ko "MCP : réponse inattendue ${R:0:120}"; fi

R=$(tg $((TG_BASE + 1)) "evenements a Casablanca")
if echo "$R" | grep -q '"method":"sendMessage"'; then ok "Telegram : réponse à une recherche d'événements"; else ko "Telegram : réponse inattendue ${R:0:120}"; fi
R=$(tg $((TG_BASE + 2)) "je veux reserver 2 places")
if echo "$R" | grep -q "ni payer"; then ok "Telegram : refus de réserver, payer ou annuler (FR-018)"; else ko "Telegram : pas de refus ${R:0:120}"; fi
tg $((TG_BASE + 3)) "aide" > /dev/null
check "Telegram : la même update renvoyée est acquittée sans réponse" "{}" "$(tg $((TG_BASE + 3)) "aide")"
check "Telegram : mauvais secret" 401 \
  "$(http -X POST -H "$J" -H "X-Telegram-Bot-Api-Secret-Token: autre" --data '{"update_id":1}' "$G/webhooks/telegram")"
check "Telegram : sans secret" 401 "$(http -X POST -H "$J" --data '{"update_id":1}' "$G/webhooks/telegram")"

check "assistant web : réponse avec jeton" 200 \
  "$(http -X POST -H "$C1" -H "$J" --data '{"message":"evenements a Rabat"}' "$API/assistant/chat")"
check "assistant web : sans jeton" 401 "$(http -X POST -H "$J" --data '{"message":"bonjour"}' "$API/assistant/chat")"
section "7d. Annulation d'une réservation confirmée et remboursement (FR-012)"
wait_payment() { # idPaiement etatAttendu : attend 20 s au plus
  local i s
  for i in $(seq 1 20); do
    s=$(curl -gs -H "$C1" "$API/payments/$1" | status_of)
    if [ "$s" = "$2" ]; then echo "$s"; return; fi
    sleep 1
  done
  echo "$s"
}
wait_ticket_status() { # idReservation etatAttendu : attend 20 s au plus
  local i s
  for i in $(seq 1 20); do
    s=$(curl -gs -H "$C1" "$API/tickets/booking/$1" | status_of)
    if [ "$s" = "$2" ]; then echo "$s"; return; fi
    sleep 1
  done
  echo "$s"
}
R=$(create_booking 2 1 "demo-e-$RANDOM$RANDOM")
RID=$(echo "$R" | id_of)
RPID=$(echo "$R" | sed -E 's/.*"paymentId":([0-9]+).*/\1/')
if is_number "$RID" && is_number "$RPID"; then
  curl -gs -o /dev/null -X POST -H "$C1" -H "$J" --data '{"outcome":"SUCCESS"}' "$API/payments/$RPID/simulate"
  check "réservation confirmée avant annulation" CONFIRMED "$(wait_booking "$RID" CONFIRMED)"
  check "billet émis avant annulation" 1 "$(wait_tickets "$RID" 1)"
  check "annulation d'une réservation confirmée" CANCELLED \
    "$(curl -gs -X POST -H "$C1" "$API/bookings/$RID/cancel" | status_of)"
  check "paiement remboursé (événement Kafka)" REFUNDED "$(wait_payment "$RPID" REFUNDED)"
  check "billet annulé (événement Kafka)" CANCELLED "$(wait_ticket_status "$RID" CANCELLED)"
  check "notification de remboursement reçue" found "$(wait_notification "$RID" PaymentRefunded)"
  check "seconde annulation refusée" 409 "$(http -X POST -H "$C1" "$API/bookings/$RID/cancel")"
else
  ko "réservation payante pour le remboursement non créée : $R"
fi
section "8. Documentation OpenAPI des services"
for p in 8081:customer 8082:event 8083:booking 8084:payment 8085:notification 8086:ticket 8088:assistant; do
  check "OpenAPI ${p#*:}-service" 200 "$(http "http://localhost:${p%%:*}/v3/api-docs")"
done

echo
echo "Résultat : $PASS réussis, $FAIL échecs"
[ "$FAIL" -eq 0 ]