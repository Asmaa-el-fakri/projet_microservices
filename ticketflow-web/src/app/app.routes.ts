import { Routes } from '@angular/router';
import { authGuard } from './auth/auth.guard';
import { ForbiddenPage } from './auth/forbidden-page';
import { AssistantPage } from './assistant/assistant-page';
import { BookPage } from './booking/book-page';
import { MyBookingsPage } from './booking/my-bookings-page';
import { CatalogPage } from './event/catalog-page';
import { EventDetailPage } from './event/event-detail-page';
import { MyNotificationsPage } from './notification/my-notifications-page';
import { ProfilePage } from './profile/profile-page';
import { roleGuard } from './auth/auth.guard';
import { EventFormPage } from './organizer/event-form-page';
import { OrganizerListPage } from './organizer/organizer-list-page';
import { MyTicketsPage } from './ticket/my-tickets-page';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'events' },
  { path: 'events', component: CatalogPage, title: 'Événements – TicketFlow' },
  { path: 'events/:id', component: EventDetailPage, title: 'Événement – TicketFlow' },
  { path: 'events/:id/book', component: BookPage, canActivate: [authGuard], title: 'Réserver – TicketFlow' },
  { path: 'bookings', component: MyBookingsPage, canActivate: [authGuard], title: 'Mes réservations – TicketFlow' },
  { path: 'tickets', component: MyTicketsPage, canActivate: [authGuard], title: 'Mes billets – TicketFlow' },
  { path: 'notifications', component: MyNotificationsPage, canActivate: [authGuard], title: 'Notifications – TicketFlow' },
  { path: 'assistant', component: AssistantPage, canActivate: [authGuard], title: 'Assistant – TicketFlow' },
  { path: 'profile', component: ProfilePage, canActivate: [authGuard], title: 'Mon profil – TicketFlow' },
  { path: 'forbidden', component: ForbiddenPage, title: 'Accès refusé – TicketFlow' },
  { path: 'organizer', component: OrganizerListPage, canActivate: [roleGuard('ORGANIZER')], title: 'Mes événements – TicketFlow' },
  { path: 'organizer/new', component: EventFormPage, canActivate: [roleGuard('ORGANIZER')], title: 'Créer un événement – TicketFlow' },
  { path: 'organizer/:id/edit', component: EventFormPage, canActivate: [roleGuard('ORGANIZER')], title: 'Modifier un événement – TicketFlow' },
  { path: '**', redirectTo: 'events' },
];
