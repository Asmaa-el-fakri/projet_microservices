import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EventItem } from './event.model';
import { EventService } from './event.service';

type LoadError = 'notfound' | 'unreachable' | 'other';

@Component({
  selector: 'app-event-detail-page',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    <main id="main" class="container">
      <a routerLink="/events" class="back">&larr; Retour au catalogue</a>

      @if (loading()) {
        <div class="state-card">
          <p class="loading" aria-live="polite">Chargement…</p>
        </div>
      } @else if (error() === 'notfound') {
        <div class="state-card">
          <h1>Événement introuvable</h1>
          <p>Cet événement n'existe pas ou n'est plus disponible.</p>
        </div>
      } @else if (error() === 'unreachable') {
        <p class="alert alert-error" role="alert">Impossible de joindre le serveur. Vérifie que le Gateway est démarré.</p>
      } @else if (error()) {
        <p class="alert alert-error" role="alert">Une erreur est survenue. Réessaie plus tard.</p>
      } @else if (item(); as e) {
        <article class="detail-card">
          <header class="detail-header">
            <span class="badge">{{ e.category }}</span>
            <h1>{{ e.title }}</h1>
            <p class="summary">{{ e.summary }}</p>
          </header>

          <dl class="details-list">
            <div class="detail-row">
              <dt>Date</dt>
              <dd><time [attr.datetime]="e.eventDate">{{ e.eventDate | date: 'dd/MM/yyyy HH:mm' }}</time></dd>
            </div>
            <div class="detail-row">
              <dt>Lieu</dt>
              <dd>{{ e.venue }}, {{ e.city }}</dd>
            </div>
            <div class="detail-row">
              <dt>Prix</dt>
              <dd class="price">{{ e.price === 0 ? 'Gratuit' : (e.price | number: '1.0-2') + ' MAD' }}</dd>
            </div>
            <div class="detail-row">
              <dt>Capacité</dt>
              <dd>{{ e.capacity }} places</dd>
            </div>
          </dl>

          <div class="action-bar">
            <a class="book" [routerLink]="['/events', e.id, 'book']">Réserver</a>
            <p class="hint">Une connexion est demandée pour réserver.</p>
          </div>
        </article>
      }
    </main>
  `,
  styles: `
    :host {
      display: block;
      background-color: #f8fafc;
      min-height: 100vh;
      color: #1e293b;
      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
    }

    .container {
      max-width: 760px;
      margin: 0 auto;
      padding: 2.5rem 1.25rem 3.5rem;
    }

    .back {
      display: inline-block;
      margin-bottom: 1.5rem;
      font-size: 0.92rem;
      font-weight: 500;
      color: #475569;
      text-decoration: none;
      transition: color 0.15s ease;
    }

    .back:hover {
      color: #0f172a;
      text-decoration: underline;
    }

    .detail-card,
    .state-card {
      background: #ffffff;
      border: 1px solid #e2e8f0;
      border-radius: 8px;
      padding: 2rem;
      box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
    }

    .state-card h1 {
      margin: 0 0 0.5rem;
      font-size: 1.5rem;
      color: #0f172a;
    }

    .state-card p {
      margin: 0;
      color: #64748b;
    }

    .loading {
      color: #475569;
      font-weight: 500;
    }

    .detail-header {
      border-bottom: 1px solid #e2e8f0;
      padding-bottom: 1.5rem;
      margin-bottom: 1.5rem;
    }

    .badge {
      display: inline-block;
      padding: 0.22rem 0.6rem;
      font-size: 0.75rem;
      font-weight: 600;
      color: #334155;
      background: #f1f5f9;
      border: 1px solid #e2e8f0;
      border-radius: 4px;
      text-transform: uppercase;
      letter-spacing: 0.03em;
      margin-bottom: 0.85rem;
    }

    .detail-header h1 {
      margin: 0 0 0.75rem;
      font-size: 1.85rem;
      font-weight: 700;
      line-height: 1.25;
      letter-spacing: -0.02em;
      color: #0f172a;
    }

    .summary {
      margin: 0;
      font-size: 1.05rem;
      line-height: 1.6;
      color: #334155;
    }

    .details-list {
      margin: 0 0 2rem;
      border: 1px solid #e2e8f0;
      border-radius: 6px;
      overflow: hidden;
    }

    .detail-row {
      display: grid;
      grid-template-columns: 140px 1fr;
      padding: 0.85rem 1.15rem;
      border-bottom: 1px solid #f1f5f9;
    }

    .detail-row:last-child {
      border-bottom: 0;
    }

    @media (max-width: 520px) {
      .detail-row {
        grid-template-columns: 1fr;
        gap: 0.2rem;
      }
    }

    dt {
      font-size: 0.85rem;
      font-weight: 600;
      color: #64748b;
      text-transform: uppercase;
      letter-spacing: 0.03em;
    }

    dd {
      margin: 0;
      font-size: 0.95rem;
      color: #0f172a;
    }

    .price {
      font-weight: 700;
    }

    .action-bar {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      gap: 0.6rem;
    }

    .book {
      display: inline-block;
      padding: 0.7rem 1.6rem;
      border-radius: 6px;
      background: #1e293b;
      color: #ffffff;
      text-decoration: none;
      font-size: 0.95rem;
      font-weight: 500;
      transition: background-color 0.15s ease;
    }

    .book:hover {
      background: #0f172a;
    }

    .hint {
      margin: 0;
      color: #64748b;
      font-size: 0.88rem;
    }

    .alert {
      padding: 0.9rem 1.1rem;
      border-radius: 6px;
      font-size: 0.92rem;
      font-weight: 500;
      margin: 0;
    }

    .alert-error {
      background-color: #fef2f2;
      border: 1px solid #fecaca;
      color: #991b1b;
    }
  `,
})
export class EventDetailPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(EventService);
  private readonly titleService = inject(Title);

  readonly item = signal<EventItem | null>(null);
  readonly loading = signal(true);
  readonly error = signal<LoadError | null>(null);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.error.set('notfound');
      this.loading.set(false);
      return;
    }
    this.service.get(id).subscribe({
      next: (e) => {
        this.item.set(e);
        this.titleService.setTitle(`${e.title} – TicketFlow`);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(err.status === 404 ? 'notfound' : err.status === 0 ? 'unreachable' : 'other');
        this.loading.set(false);
      },
    });
  }
}
