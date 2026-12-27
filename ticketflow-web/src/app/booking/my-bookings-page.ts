import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { DEMO_PAYMENT } from '../config';
import { BOOKING_STATUS_LABEL, Booking, BookingStatus, PaymentOutcome } from './booking.model';
import { BookingService, bookingErrorMessage } from './booking.service';

@Component({
  selector: 'app-my-bookings-page',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    <main id="main" class="container">
      <h1>Mes réservations</h1>

      <p class="status" aria-live="polite">
        @if (loading()) {
          Chargement…
        } @else if (!error()) {
          {{ bookings().length }} réservation(s)
        }
      </p>

      @if (info()) {
        <p class="info" role="status">{{ info() }}</p>
      }
      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }

      @if (!loading() && !error() && bookings().length === 0) {
        <p>Tu n'as encore aucune réservation. <a routerLink="/events">Voir le catalogue</a></p>
      }

      <ul class="cards">
        @for (b of bookings(); track b.id) {
          <li class="card">
            <h2>Réservation n° {{ b.id }}</h2>
            <p class="meta">
              <a [routerLink]="['/events', b.eventId]">Événement n° {{ b.eventId }}</a>
              · {{ b.quantity }} place(s)
            </p>
            <p class="price">
              {{ b.totalPrice === 0 ? 'Gratuit' : (b.totalPrice | number: '1.0-2') + ' MAD' }}
            </p>
            <p>
              <span class="badge" [attr.data-status]="b.status">{{ label(b.status) }}</span>
            </p>
            <p class="meta">
              Créée le <time [attr.datetime]="b.createdAt">{{ b.createdAt | date: 'dd/MM/yyyy HH:mm' }}</time>
            </p>

            @if (b.status === 'PENDING_PAYMENT') {
              <div class="actions">
                @if (demo && b.paymentId !== null) {
                  <button type="button" (click)="pay(b, 'SUCCESS')" [disabled]="busy()">Payer (démo)</button>
                  <button type="button" class="secondary" (click)="pay(b, 'FAILURE')" [disabled]="busy()">
                    Simuler un échec
                  </button>
                }
                <button type="button" class="danger" (click)="cancel(b)" [disabled]="busy()">Annuler</button>
              </div>
              <p class="hint">Sans paiement, la réservation expire au bout de 15 minutes.</p>
            }
            @if (b.status === 'CONFIRMED') {
              <div class="actions">
                <a class="link" routerLink="/tickets">Voir mes billets</a>
                <button type="button" class="danger" (click)="cancel(b)" [disabled]="busy()">
                  {{ b.totalPrice > 0 ? 'Annuler et être remboursé' : 'Annuler' }}
                </button>
              </div>
              <p class="hint">Annulation possible jusqu'à 48 heures avant l'événement.</p>
            }
          </li>
        }
      </ul>
    </main>
  `,
  styles: `
    .container { max-width: 1100px; margin: 0 auto; padding: 1rem; }
    .cards { list-style: none; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 1rem; }
    .card { border: 1px solid #d1d5db; border-radius: 10px; padding: 1rem; background: #fff; }
    .card h2 { margin: 0 0 0.25rem; font-size: 1.15rem; }
    .meta { color: #4b5563; font-size: 0.9rem; }
    .price { font-weight: 700; }
    .badge { display: inline-block; padding: 0.15rem 0.6rem; border-radius: 999px; font-size: 0.85rem; font-weight: 600; background: #e5e7eb; color: #111827; }
    .badge[data-status='CONFIRMED'] { background: #dcfce7; color: #166534; }
    .badge[data-status='PENDING_PAYMENT'] { background: #fef9c3; color: #854d0e; }
    .badge[data-status='CANCELLED'], .badge[data-status='EXPIRED'] { background: #fee2e2; color: #991b1b; }
    .actions { display: flex; gap: 0.5rem; flex-wrap: wrap; align-items: center; }
    .link { color: #1d4ed8; }
    button { padding: 0.5rem 0.9rem; border: 0; border-radius: 6px; background: #1d4ed8; color: #fff; font: inherit; cursor: pointer; }
    button.secondary { background: #e5e7eb; color: #111827; }
    button.danger { background: #b91c1c; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
    .hint { color: #4b5563; font-size: 0.85rem; }
    .info { color: #166534; font-weight: 600; }
    .error { color: #b91c1c; font-weight: 600; }
  `,
})
export class MyBookingsPage implements OnInit, OnDestroy {
  private readonly service = inject(BookingService);

  readonly demo = DEMO_PAYMENT;
  readonly bookings = signal<Booking[]>([]);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);

  private timers: ReturnType<typeof setTimeout>[] = [];

  ngOnInit(): void {
    this.load(false);
  }

  ngOnDestroy(): void {
    this.timers.forEach((t) => clearTimeout(t));
  }

  label(status: BookingStatus): string {
    return BOOKING_STATUS_LABEL[status];
  }

  pay(b: Booking, outcome: PaymentOutcome): void {
    if (b.paymentId === null) {
      return;
    }
    this.run(
      this.service.simulatePayment(b.paymentId, outcome),
      outcome === 'SUCCESS'
        ? 'Paiement simulé : la confirmation arrive dans quelques secondes…'
        : "Échec simulé : l'annulation arrive dans quelques secondes…",
    );
  }

  cancel(b: Booking): void {
    const refund = b.status === 'CONFIRMED' && b.totalPrice > 0;
    const question =
      b.status === 'CONFIRMED'
        ? refund
          ? `Annuler la réservation n° ${b.id} ? Le paiement sera remboursé et tes billets seront annulés.`
          : `Annuler la réservation n° ${b.id} ? Tes billets seront annulés.`
        : `Annuler la réservation n° ${b.id} ?`;
    if (!confirm(question)) {
      return;
    }
    this.run(
      this.service.cancel(b.id),
      refund
        ? `Réservation n° ${b.id} annulée : le remboursement arrive dans quelques secondes.`
        : `Réservation n° ${b.id} annulée.`,
    );
  }

  private run(call: Observable<unknown>, message: string): void {
    this.busy.set(true);
    this.info.set(null);
    this.error.set(null);
    call.subscribe({
      next: () => {
        this.info.set(message);
        this.busy.set(false);
        this.refreshSoon();
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(bookingErrorMessage(err));
        this.busy.set(false);
        this.load(true);
      },
    });
  }

  // Le changement d'état après un paiement passe par Kafka : on recharge plusieurs fois.
  private refreshSoon(): void {
    this.load(true);
    this.timers.push(setTimeout(() => this.load(true), 1500));
    this.timers.push(setTimeout(() => this.load(true), 4000));
  }

  private load(silent: boolean): void {
    if (!silent) {
      this.loading.set(true);
      this.error.set(null);
    }
    this.service.mine().subscribe({
      next: (list) => {
        this.bookings.set(list);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(bookingErrorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
