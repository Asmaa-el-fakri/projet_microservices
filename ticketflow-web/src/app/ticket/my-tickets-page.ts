import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TICKET_STATUS_LABEL, Ticket, TicketStatus } from '../booking/booking.model';
import { BookingService, bookingErrorMessage } from '../booking/booking.service';

@Component({
  selector: 'app-my-tickets-page',
  imports: [DatePipe, RouterLink],
  template: `
    <main id="main" class="container">
      <h1>Mes billets</h1>

      <p class="status" aria-live="polite">
        @if (loading()) {
          Chargement…
        } @else if (!error()) {
          {{ tickets().length }} billet(s)
        }
      </p>

      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }

      @if (!loading() && !error() && tickets().length === 0) {
        <p>
          Aucun billet pour le moment. Les billets apparaissent quelques secondes après la confirmation
          d'une réservation.
          <button type="button" class="secondary" (click)="load()">Actualiser</button>
        </p>
        <p><a routerLink="/bookings">Voir mes réservations</a></p>
      }

      <ul class="cards">
        @for (t of tickets(); track t.id) {
          <li class="card">
            <h2>Billet n° {{ t.id }} · place {{ t.placeNumber }}</h2>
            <p class="meta">
              <a [routerLink]="['/events', t.catalogEventId]">Événement n° {{ t.catalogEventId }}</a>
              · réservation n° {{ t.bookingId }}
            </p>
            <p><span class="badge" [attr.data-status]="t.status">{{ label(t.status) }}</span></p>
            <p class="meta">Code de contrôle (personnel, ne le partage pas) :</p>
            <p class="code">{{ t.verificationCode }}</p>
            <p class="meta">
              Émis le <time [attr.datetime]="t.issuedAt">{{ t.issuedAt | date: 'dd/MM/yyyy HH:mm' }}</time>
            </p>
          </li>
        }
      </ul>
    </main>
  `,
  styles: `
    .container { max-width: 1100px; margin: 0 auto; padding: 1rem; }
    .cards { list-style: none; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 1rem; }
    .card { border: 1px solid #d1d5db; border-radius: 10px; padding: 1rem; background: #fff; }
    .card h2 { margin: 0 0 0.25rem; font-size: 1.15rem; }
    .meta { color: #4b5563; font-size: 0.9rem; }
    .code { font-family: ui-monospace, Consolas, monospace; font-size: 1rem; word-break: break-all; background: #f3f4f6; padding: 0.5rem; border-radius: 6px; }
    .badge { display: inline-block; padding: 0.15rem 0.6rem; border-radius: 999px; font-size: 0.85rem; font-weight: 600; background: #e5e7eb; color: #111827; }
    .badge[data-status='VALID'] { background: #dcfce7; color: #166534; }
    .badge[data-status='CANCELLED'] { background: #fee2e2; color: #991b1b; }
    button { padding: 0.45rem 0.9rem; border: 0; border-radius: 6px; background: #1d4ed8; color: #fff; font: inherit; cursor: pointer; }
    button.secondary { background: #e5e7eb; color: #111827; }
    .error { color: #b91c1c; font-weight: 600; }
  `,
})
export class MyTicketsPage implements OnInit {
  private readonly service = inject(BookingService);

  readonly tickets = signal<Ticket[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.load();
  }

  label(status: TicketStatus): string {
    return TICKET_STATUS_LABEL[status];
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.service.myTickets().subscribe({
      next: (list) => {
        this.tickets.set(list);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(bookingErrorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
