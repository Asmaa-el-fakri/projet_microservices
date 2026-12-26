import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config';
import { Booking, Payment, PaymentOutcome, Ticket } from './booking.model';

@Injectable({ providedIn: 'root' })
export class BookingService {
  private readonly http = inject(HttpClient);

  // La même clé d'idempotence rejouée renvoie la même réservation : pas de doublon si le réseau coupe.
  create(eventId: number, quantity: number, idempotencyKey: string): Observable<Booking> {
    return this.http.post<Booking>(
      `${API_BASE_URL}/bookings`,
      { eventId, quantity },
      { headers: new HttpHeaders({ 'Idempotency-Key': idempotencyKey }) },
    );
  }

  mine(): Observable<Booking[]> {
    return this.http.get<Booking[]>(`${API_BASE_URL}/bookings`);
  }

  cancel(id: number): Observable<Booking> {
    return this.http.post<Booking>(`${API_BASE_URL}/bookings/${id}/cancel`, null);
  }

  // Paiement simulé (démonstration) : la réservation change d'état quelques secondes plus tard, via Kafka.
  simulatePayment(paymentId: number, outcome: PaymentOutcome): Observable<Payment> {
    return this.http.post<Payment>(`${API_BASE_URL}/payments/${paymentId}/simulate`, { outcome });
  }

  myTickets(): Observable<Ticket[]> {
    return this.http.get<Ticket[]>(`${API_BASE_URL}/tickets`);
  }
}

// Messages d'erreur lisibles. Pour 409 et 503, le serveur envoie la raison dans "detail".
export function bookingErrorMessage(err: HttpErrorResponse): string {
  const detail: string | null = typeof err.error?.detail === 'string' ? err.error.detail : null;
  switch (err.status) {
    case 0:
      return 'Impossible de joindre le serveur. Vérifie que le Gateway est démarré.';
    case 400:
      return 'Requête invalide : vérifie la quantité (de 1 à 10).';
    case 401:
      return 'Ta session a expiré : reconnecte-toi.';
    case 403:
      return 'Cette action est réservée aux comptes clients.';
    case 404:
      return 'Élément introuvable.';
    case 409:
      return detail ?? "Cette action n'est pas possible dans l'état actuel.";
    case 503:
      return detail ?? 'Un service est momentanément indisponible. Réessaie dans quelques instants.';
    default:
      return 'Une erreur est survenue. Réessaie plus tard.';
  }
}
