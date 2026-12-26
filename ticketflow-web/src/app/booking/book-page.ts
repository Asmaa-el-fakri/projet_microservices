import { DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { EventItem } from '../event/event.model';
import { EventService } from '../event/event.service';
import { BookingService, bookingErrorMessage } from './booking.service';

const MAX_QUANTITY = 10;

@Component({
  selector: 'app-book-page',
  imports: [FormsModule, DecimalPipe, RouterLink],
  template: `
    <main id="main" class="container">
      <a [routerLink]="['/events', eventId]" class="back">← Retour à l'événement</a>
      <h1>Réserver</h1>

      @if (loading()) {
        <p aria-live="polite">Chargement…</p>
      } @else if (loadError()) {
        <p class="error" role="alert">{{ loadError() }}</p>
      } @else if (item(); as e) {
        <p class="event">{{ e.title }} · {{ e.city }}</p>

        <form (ngSubmit)="submit(e)" aria-label="Réservation">
          <div class="field">
            <label for="quantity">Nombre de places (de 1 à {{ max }})</label>
            <input id="quantity" name="quantity" type="number" min="1" [attr.max]="max" step="1"
                   [(ngModel)]="quantity" required />
          </div>

          <p class="total">
            Prix unitaire :
            {{ e.price === 0 ? 'Gratuit' : (e.price | number: '1.0-2') + ' MAD' }}
            @if (e.price > 0) {
              · Total : <strong>{{ e.price * quantity | number: '1.0-2' }} MAD</strong>
            }
          </p>

          @if (submitError()) {
            <p class="error" role="alert">{{ submitError() }}</p>
          }

          <button type="submit" [disabled]="submitting()">
            {{ submitting() ? 'Réservation en cours…' : 'Confirmer la réservation' }}
          </button>
          <p class="hint">
            Une réservation payante reste en attente de paiement pendant 15 minutes, puis elle expire.
          </p>
        </form>
      }
    </main>
  `,
  styles: `
    .container { max-width: 800px; margin: 0 auto; padding: 1rem; }
    .back { display: inline-block; margin-bottom: 1rem; color: #1d4ed8; }
    .event { font-size: 1.1rem; font-weight: 600; }
    .field { display: flex; flex-direction: column; gap: 0.25rem; max-width: 220px; margin: 1rem 0; }
    label { font-weight: 600; font-size: 0.9rem; }
    input { padding: 0.5rem; border: 1px solid #6b7280; border-radius: 6px; font: inherit; }
    button { padding: 0.6rem 1.2rem; border: 0; border-radius: 6px; background: #1d4ed8; color: #fff; font: inherit; cursor: pointer; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
    .hint { color: #4b5563; font-size: 0.9rem; }
    .error { color: #b91c1c; font-weight: 600; }
  `,
})
export class BookPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly events = inject(EventService);
  private readonly bookings = inject(BookingService);

  readonly max = MAX_QUANTITY;
  eventId = 0;
  quantity = 1;

  readonly item = signal<EventItem | null>(null);
  readonly loading = signal(true);
  readonly loadError = signal<string | null>(null);
  readonly submitting = signal(false);
  readonly submitError = signal<string | null>(null);

  // Clé d'idempotence : on la garde tant que la quantité ne change pas, pour qu'un renvoi
  // (réseau coupé, double clic) ne crée jamais deux réservations.
  private key = '';
  private keyQuantity = 0;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.loadError.set('Événement introuvable.');
      this.loading.set(false);
      return;
    }
    this.eventId = id;
    this.events.get(id).subscribe({
      next: (e) => {
        this.item.set(e);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.loadError.set(bookingErrorMessage(err));
        this.loading.set(false);
      },
    });
  }

  submit(e: EventItem): void {
    const q = Number(this.quantity);
    if (!Number.isInteger(q) || q < 1 || q > MAX_QUANTITY) {
      this.submitError.set(`Choisis un nombre de places entier entre 1 et ${MAX_QUANTITY}.`);
      return;
    }
    this.submitting.set(true);
    this.submitError.set(null);
    this.bookings.create(e.id, q, this.keyFor(q)).subscribe({
      next: () => {
        void this.router.navigate(['/bookings']);
      },
      error: (err: HttpErrorResponse) => {
        this.submitError.set(bookingErrorMessage(err));
        this.submitting.set(false);
      },
    });
  }

  private keyFor(quantity: number): string {
    if (!this.key || this.keyQuantity !== quantity) {
      this.key =
        typeof crypto !== 'undefined' && 'randomUUID' in crypto
          ? crypto.randomUUID()
          : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
      this.keyQuantity = quantity;
    }
    return this.key;
  }
}
