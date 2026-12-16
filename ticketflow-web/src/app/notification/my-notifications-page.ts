import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { bookingErrorMessage } from '../booking/booking.service';
import { AppNotification, NotificationService } from './notification.service';

@Component({
  selector: 'app-my-notifications-page',
  imports: [DatePipe, RouterLink],
  template: `
    <main id="main" class="container">
      <h1>Notifications</h1>

      <p class="status" aria-live="polite">
        @if (loading()) {
          Chargement…
        } @else if (!error()) {
          {{ items().length }} notification(s), {{ unread() }} non lue(s)
          <button type="button" class="secondary" (click)="load()">Actualiser</button>
        }
      </p>

      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }

      @if (!loading() && !error() && items().length === 0) {
        <p>Aucune notification pour le moment. <a routerLink="/events">Voir le catalogue</a></p>
      }

      <ul class="list">
        @for (n of items(); track n.id) {
          <li class="item" [class.unread]="!n.read">
            <div>
              <h2>{{ n.title }}</h2>
              <p>{{ n.message }}</p>
              <p class="meta">
                <time [attr.datetime]="n.createdAt">{{ n.createdAt | date: 'dd/MM/yyyy HH:mm' }}</time>
                @if (n.bookingId !== null) {
                  · <a routerLink="/bookings">réservation n° {{ n.bookingId }}</a>
                }
              </p>
            </div>
            @if (!n.read) {
              <button type="button" (click)="read(n)">Marquer comme lue</button>
            }
          </li>
        }
      </ul>
    </main>
  `,
  styles: `
    .container { max-width: 800px; margin: 0 auto; padding: 1rem; }
    .list { list-style: none; padding: 0; display: grid; gap: 0.75rem; }
    .item { display: flex; justify-content: space-between; gap: 1rem; align-items: flex-start; border: 1px solid #d1d5db; border-radius: 10px; padding: 0.75rem 1rem; background: #fff; }
    .item.unread { border-left: 5px solid #1d4ed8; background: #eff6ff; }
    .item h2 { margin: 0 0 0.25rem; font-size: 1.05rem; }
    .item p { margin: 0.15rem 0; }
    .meta { color: #4b5563; font-size: 0.85rem; }
    button { padding: 0.4rem 0.8rem; border: 0; border-radius: 6px; background: #1d4ed8; color: #fff; font: inherit; cursor: pointer; white-space: nowrap; }
    button.secondary { background: #e5e7eb; color: #111827; margin-left: 0.5rem; }
    .error { color: #b91c1c; font-weight: 600; }
  `,
})
export class MyNotificationsPage implements OnInit {
  private readonly service = inject(NotificationService);

  readonly items = signal<AppNotification[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.load();
  }

  unread(): number {
    return this.items().filter((n) => !n.read).length;
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.service.mine().subscribe({
      next: (list) => {
        this.items.set(list);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(bookingErrorMessage(err));
        this.loading.set(false);
      },
    });
  }

  read(n: AppNotification): void {
    this.service.markRead(n.id).subscribe({
      next: (updated) => this.items.update((list) => list.map((x) => (x.id === updated.id ? updated : x))),
      error: (err: HttpErrorResponse) => this.error.set(bookingErrorMessage(err)),
    });
  }
}
