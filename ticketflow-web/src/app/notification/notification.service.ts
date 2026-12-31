import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config';

export interface AppNotification {
  id: number;
  eventType: string;
  bookingId: number | null;
  title: string;
  message: string;
  createdAt: string;
  read: boolean;
}

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);

  mine(): Observable<AppNotification[]> {
    return this.http.get<AppNotification[]>(`${API_BASE_URL}/notifications`);
  }

  markRead(id: number): Observable<AppNotification> {
    return this.http.post<AppNotification>(`${API_BASE_URL}/notifications/${id}/read`, null);
  }
}
