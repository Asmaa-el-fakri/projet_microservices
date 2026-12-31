import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { EventItem } from './event.model';
import { EventService } from './event.service';

@Component({
  selector: 'app-catalog-page',
  imports: [FormsModule, DatePipe, DecimalPipe, RouterLink],
  template: `
    <main id="main" class="container">
      <header class="page-header">
        <h1>Événements</h1>
        <p class="subtitle">Consultez et filtrez l'ensemble des événements disponibles.</p>
      </header>

      <section class="filters-panel" aria-label="Filtres de recherche">
        <form class="filters" (ngSubmit)="onSubmit()" aria-label="Recherche d'événements">
          <div class="field field-wide">
            <label for="q">Recherche</label>
            <input id="q" name="q" type="search" maxlength="100"
                   placeholder="Titre ou résumé" [(ngModel)]="q" />
          </div>

          <div class="field">
            <label for="city">Ville</label>
            <input id="city" name="city" type="text" placeholder="Ex. Casablanca" [(ngModel)]="city" />
          </div>

          <div class="field">
            <label for="category">Catégorie</label>
            <input id="category" name="category" type="text" placeholder="Ex. Conférence" [(ngModel)]="category" />
          </div>

          <div class="field">
            <label for="dateFrom">Du</label>
            <input id="dateFrom" name="dateFrom" type="date" [(ngModel)]="dateFrom" />
          </div>

          <div class="field">
            <label for="dateTo">Au</label>
            <input id="dateTo" name="dateTo" type="date" [(ngModel)]="dateTo" />
          </div>

          <div class="field">
            <label for="minPrice">Prix min</label>
            <input id="minPrice" name="minPrice" type="number"
                   min="0" step="0.01" placeholder="0" [(ngModel)]="minPrice" />
          </div>

          <div class="field">
            <label for="maxPrice">Prix max</label>
            <input id="maxPrice" name="maxPrice" type="number"
                   min="0" step="0.01" placeholder="Max" [(ngModel)]="maxPrice" />
          </div>

          <div class="field">
            <label for="sort">Trier par</label>
            <select id="sort" name="sort" [(ngModel)]="sort" (ngModelChange)="onSubmit()">
              <option value="eventDate">Date</option>
              <option value="price">Prix</option>
              <option value="title">Titre</option>
            </select>
          </div>

          <div class="field">
            <label for="direction">Ordre</label>
            <select id="direction" name="direction" [(ngModel)]="direction" (ngModelChange)="onSubmit()">
              <option value="asc">Croissant</option>
              <option value="desc">Décroissant</option>
            </select>
          </div>

          <div class="field">
            <label for="size">Par page</label>
            <select id="size" name="size" [(ngModel)]="size" (ngModelChange)="onSubmit()">
              <option [ngValue]="3">3</option>
              <option [ngValue]="6">6</option>
              <option [ngValue]="12">12</option>
            </select>
          </div>

          <div class="actions">
            <button type="submit" class="btn-primary">Rechercher</button>
            <button type="button" class="btn-secondary" (click)="reset()">
              Réinitialiser
            </button>
          </div>
        </form>
      </section>

      @if (formError()) {
        <p class="alert alert-error" role="alert">{{ formError() }}</p>
      }

      <div class="results-bar">
        <p class="status" aria-live="polite">
          @if (loading()) {
            Chargement…
          } @else if (!error()) {
            {{ totalElements() }} événement(s) trouvé(s)
          }
        </p>
      </div>

      @if (error()) {
        <p class="alert alert-error" role="alert">{{ error() }}</p>
      }

      @if (!loading() && !error() && events().length === 0) {
        <div class="empty-state">
          <p>Aucun événement ne correspond à votre recherche.</p>
        </div>
      }

      <ul class="cards">
        @for (e of events(); track e.id) {
          <li class="card">
            <div class="card-header">
              <span class="badge">{{ e.category }}</span>
              <time class="date" [attr.datetime]="e.eventDate">
                {{ e.eventDate | date: 'dd/MM/yyyy HH:mm' }}
              </time>
            </div>

            <h2>
              <a [routerLink]="['/events', e.id]">{{ e.title }}</a>
            </h2>

            <p class="meta">
              {{ e.city }} · {{ e.venue }}
            </p>

            <p class="summary">{{ e.summary }}</p>

            <div class="card-footer">
              <p class="price">
                {{ e.price === 0 ? 'Gratuit' : (e.price | number: '1.0-2') + ' MAD' }}
              </p>
              <a class="card-link" [routerLink]="['/events', e.id]">Détails</a>
            </div>
          </li>
        }
      </ul>

      @if (totalPages() > 1) {
        <nav class="pager" aria-label="Pagination">
          <button type="button" class="btn-secondary" (click)="goTo(page() - 1)"
                  [disabled]="page() === 0">
            Précédent
          </button>

          <span class="pager-info">Page {{ page() + 1 }} sur {{ totalPages() }}</span>

          <button type="button" class="btn-secondary" (click)="goTo(page() + 1)"
                  [disabled]="page() + 1 >= totalPages()">
            Suivant
          </button>
        </nav>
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
      max-width: 1140px;
      margin: 0 auto;
      padding: 2.5rem 1.25rem 3.5rem;
    }

    .page-header {
      margin-bottom: 1.75rem;
      border-bottom: 1px solid #e2e8f0;
      padding-bottom: 1rem;
    }

    .page-header h1 {
      margin: 0 0 0.35rem;
      font-size: 1.85rem;
      font-weight: 700;
      letter-spacing: -0.02em;
      color: #0f172a;
    }

    .subtitle {
      margin: 0;
      color: #64748b;
      font-size: 0.95rem;
    }

    .filters-panel {
      background: #ffffff;
      border: 1px solid #e2e8f0;
      border-radius: 8px;
      padding: 1.25rem;
      margin-bottom: 1.5rem;
      box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
    }

    .filters {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
      gap: 0.9rem 1rem;
      align-items: end;
    }

    .field-wide {
      grid-column: span 2;
    }

    @media (max-width: 640px) {
      .field-wide {
        grid-column: span 1;
      }
    }

    .field {
      display: flex;
      flex-direction: column;
      gap: 0.35rem;
    }

    label {
      font-weight: 600;
      font-size: 0.8rem;
      color: #475569;
      text-transform: uppercase;
      letter-spacing: 0.03em;
    }

    input,
    select {
      padding: 0.55rem 0.7rem;
      border: 1px solid #cbd5e1;
      border-radius: 6px;
      background-color: #ffffff;
      color: #0f172a;
      font: inherit;
      font-size: 0.92rem;
      transition: border-color 0.15s ease, box-shadow 0.15s ease;
    }

    input:focus,
    select:focus {
      outline: none;
      border-color: #1e3a8a;
      box-shadow: 0 0 0 3px rgba(30, 58, 138, 0.12);
    }

    .actions {
      display: flex;
      gap: 0.5rem;
      align-items: center;
    }

    button {
      padding: 0.58rem 1rem;
      border-radius: 6px;
      font: inherit;
      font-size: 0.92rem;
      font-weight: 500;
      cursor: pointer;
      transition: background-color 0.15s ease, border-color 0.15s ease;
    }

    .btn-primary {
      border: 1px solid #1e293b;
      background: #1e293b;
      color: #ffffff;
    }

    .btn-primary:hover:not(:disabled) {
      background: #0f172a;
      border-color: #0f172a;
    }

    .btn-secondary {
      border: 1px solid #cbd5e1;
      background: #ffffff;
      color: #334155;
    }

    .btn-secondary:hover:not(:disabled) {
      background: #f1f5f9;
      border-color: #94a3b8;
    }

    button:disabled {
      opacity: 0.45;
      cursor: not-allowed;
    }

    .results-bar {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 1rem;
    }

    .status {
      margin: 0;
      font-size: 0.9rem;
      color: #475569;
      font-weight: 500;
    }

    .alert {
      padding: 0.8rem 1rem;
      border-radius: 6px;
      font-size: 0.92rem;
      font-weight: 500;
      margin: 0 0 1.25rem;
    }

    .alert-error {
      background-color: #fef2f2;
      border: 1px solid #fecaca;
      color: #991b1b;
    }

    .empty-state {
      background: #ffffff;
      border: 1px dashed #cbd5e1;
      border-radius: 8px;
      padding: 2.5rem 1.5rem;
      text-align: center;
      color: #64748b;
    }

    .empty-state p {
      margin: 0;
    }

    .cards {
      list-style: none;
      padding: 0;
      margin: 0;
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
      gap: 1.25rem;
    }

    .card {
      display: flex;
      flex-direction: column;
      border: 1px solid #e2e8f0;
      border-radius: 8px;
      padding: 1.25rem;
      background: #ffffff;
      box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
      transition: border-color 0.15s ease, box-shadow 0.15s ease;
    }

    .card:hover {
      border-color: #cbd5e1;
      box-shadow: 0 4px 12px rgba(15, 23, 42, 0.06);
    }

    .card-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 0.75rem;
      margin-bottom: 0.75rem;
    }

    .badge {
      display: inline-block;
      padding: 0.2rem 0.55rem;
      font-size: 0.75rem;
      font-weight: 600;
      color: #334155;
      background: #f1f5f9;
      border: 1px solid #e2e8f0;
      border-radius: 4px;
      text-transform: uppercase;
      letter-spacing: 0.03em;
    }

    .date {
      font-size: 0.82rem;
      color: #64748b;
      white-space: nowrap;
    }

    .card h2 {
      margin: 0 0 0.35rem;
      font-size: 1.15rem;
      font-weight: 650;
      line-height: 1.35;
      color: #0f172a;
    }

    .card h2 a {
      color: inherit;
      text-decoration: none;
    }

    .card h2 a:hover {
      color: #1e3a8a;
      text-decoration: underline;
    }

    .meta {
      margin: 0 0 0.75rem;
      color: #64748b;
      font-size: 0.88rem;
    }

    .summary {
      margin: 0 0 1.25rem;
      color: #334155;
      font-size: 0.92rem;
      line-height: 1.5;
      flex: 1;
    }

    .card-footer {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding-top: 0.85rem;
      border-top: 1px solid #f1f5f9;
    }

    .price {
      margin: 0;
      font-weight: 700;
      font-size: 1rem;
      color: #0f172a;
    }

    .card-link {
      font-size: 0.88rem;
      font-weight: 600;
      color: #1e3a8a;
      text-decoration: none;
    }

    .card-link:hover {
      text-decoration: underline;
    }

    .pager {
      display: flex;
      gap: 1rem;
      align-items: center;
      justify-content: center;
      margin: 2rem 0 0;
    }

    .pager-info {
      font-size: 0.9rem;
      color: #475569;
      font-weight: 500;
    }
  `,
})
export class CatalogPage implements OnInit {
  private readonly service = inject(EventService);

  // Valeurs du formulaire
  q = '';
  city = '';
  category = '';
  dateFrom = '';
  dateTo = '';
  minPrice: number | null = null;
  maxPrice: number | null = null;
  sort = 'eventDate';
  direction: 'asc' | 'desc' = 'asc';
  size = 6;

  // État venant du serveur
  readonly events = signal<EventItem[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly formError = signal<string | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);

  ngOnInit(): void {
    this.load(0);
  }

  onSubmit(): void {
    if (this.minPrice !== null && this.maxPrice !== null &&
      this.minPrice > this.maxPrice) {
      this.formError.set(
        'Le prix minimum ne peut pas dépasser le prix maximum.'
      );
      return;
    }

    if (this.dateFrom && this.dateTo && this.dateFrom > this.dateTo) {
      this.formError.set(
        'La date de début ne peut pas être après la date de fin.'
      );
      return;
    }

    this.formError.set(null);
    this.load(0);
  }

  reset(): void {
    this.q = '';
    this.city = '';
    this.category = '';
    this.dateFrom = '';
    this.dateTo = '';
    this.minPrice = null;
    this.maxPrice = null;
    this.sort = 'eventDate';
    this.direction = 'asc';
    this.size = 6;

    this.formError.set(null);
    this.load(0);
  }

  goTo(p: number): void {
    if (p >= 0 && p < this.totalPages()) {
      this.load(p);
    }
  }

  private load(page: number): void {
    this.loading.set(true);
    this.error.set(null);

    this.service.search({
      q: this.q,
      city: this.city,
      category: this.category,
      dateFrom: this.dateFrom,
      dateTo: this.dateTo,
      minPrice: this.minPrice,
      maxPrice: this.maxPrice,
      sort: this.sort,
      direction: this.direction,
      page,
      size: this.size,
    }).subscribe({
      next: (res) => {
        this.events.set(res.content);
        this.page.set(res.page.number);
        this.totalPages.set(res.page.totalPages);
        this.totalElements.set(res.page.totalElements);
        this.loading.set(false);
      },

      error: (err: HttpErrorResponse) => {
        this.events.set([]);
        this.totalPages.set(0);
        this.totalElements.set(0);

        this.error.set(
          err.status === 0
            ? 'Impossible de joindre le serveur. Vérifie que le Gateway est démarré.'
            : err.status === 400
              ? 'Filtres invalides.'
              : 'Une erreur est survenue. Réessaie plus tard.'
        );

        this.loading.set(false);
      },
    });
  }
}
