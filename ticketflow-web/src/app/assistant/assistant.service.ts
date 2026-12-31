import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config';

export interface ChatReply {
  reply: string;
}

@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);

  chat(message: string): Observable<ChatReply> {
    return this.http.post<ChatReply>(`${API_BASE_URL}/assistant/chat`, { message });
  }

  // Efface le contexte de la conversation côté serveur (FR-024)
  reset(): Observable<void> {
    return this.http.post<void>(`${API_BASE_URL}/assistant/reset`, null);
  }
}
