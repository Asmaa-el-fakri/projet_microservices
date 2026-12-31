import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { bookingErrorMessage } from '../booking/booking.service';
import { AssistantService } from './assistant.service';

interface ChatMessage {
  from: 'user' | 'assistant';
  text: string;
}

const WELCOME: ChatMessage = {
  from: 'assistant',
  text:
    "Bonjour ! Je peux chercher des événements publiés et te donner leurs détails. " +
    "Je ne réserve, ne paie et n'annule jamais : cela se fait dans l'application.",
};

@Component({
  selector: 'app-assistant-page',
  imports: [FormsModule],
  template: `
    <main id="main" class="container">
      <h1>Assistant</h1>
      <p class="hint">
        Exemples : « événements à Casablanca », « concerts gratuits », « sport moins de 100 », « détail 2 ».
        Tu peux aussi écrire en anglais.
      </p>

      <div #log class="log" role="log" aria-live="polite" aria-label="Conversation avec l'assistant">
        @for (m of messages(); track $index) {
          <div class="msg" [class.user]="m.from === 'user'">
            <span class="who">{{ m.from === 'user' ? 'Toi' : 'Assistant' }}</span>
            <p>{{ m.text }}</p>
          </div>
        }
        @if (sending()) {
          <p class="typing">L'assistant écrit…</p>
        }
      </div>

      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }

      <div class="suggestions">
        <button type="button" class="secondary" (click)="send('événements à Casablanca')" [disabled]="sending()">
          Événements à Casablanca
        </button>
        <button type="button" class="secondary" (click)="send('concerts gratuits')" [disabled]="sending()">
          Concerts gratuits
        </button>
        <button type="button" class="secondary" (click)="send('aide')" [disabled]="sending()">Aide</button>
      </div>

      <form class="composer" (ngSubmit)="send()" aria-label="Envoyer un message à l'assistant">
        <label for="message" class="sr-only">Ton message</label>
        <input id="message" name="message" type="text" maxlength="1000" autocomplete="off"
               placeholder="Écris ta question…" [(ngModel)]="draft" [disabled]="sending()" />
        <button type="submit" [disabled]="sending() || !draft.trim()">Envoyer</button>
        <button type="button" class="secondary" (click)="reset()" [disabled]="sending()">Effacer</button>
      </form>
    </main>
  `,
  styles: `
    .container { max-width: 800px; margin: 0 auto; padding: 1rem; }
    .hint { color: #4b5563; font-size: 0.9rem; }
    .log { border: 1px solid #d1d5db; border-radius: 10px; background: #fff; padding: 0.75rem; height: 380px; overflow-y: auto; display: flex; flex-direction: column; gap: 0.6rem; }
    .msg { max-width: 85%; align-self: flex-start; background: #f3f4f6; border-radius: 10px; padding: 0.5rem 0.75rem; }
    .msg.user { align-self: flex-end; background: #dbeafe; }
    .msg p { margin: 0.15rem 0 0; white-space: pre-wrap; word-break: break-word; }
    .who { font-size: 0.75rem; font-weight: 700; color: #4b5563; }
    .typing { color: #4b5563; font-style: italic; margin: 0; }
    .suggestions { display: flex; gap: 0.5rem; flex-wrap: wrap; margin: 0.75rem 0; }
    .composer { display: flex; gap: 0.5rem; }
    .composer input { flex: 1; padding: 0.55rem; border: 1px solid #6b7280; border-radius: 6px; font: inherit; }
    button { padding: 0.5rem 0.9rem; border: 0; border-radius: 6px; background: #1d4ed8; color: #fff; font: inherit; cursor: pointer; }
    button.secondary { background: #e5e7eb; color: #111827; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
    .error { color: #b91c1c; font-weight: 600; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class AssistantPage {
  private readonly service = inject(AssistantService);
  private readonly log = viewChild<ElementRef<HTMLElement>>('log');

  draft = '';
  readonly messages = signal<ChatMessage[]>([WELCOME]);
  readonly sending = signal(false);
  readonly error = signal<string | null>(null);

  send(text?: string): void {
    const message = (text ?? this.draft).trim();
    if (!message || this.sending()) {
      return;
    }
    this.messages.update((list) => [...list, { from: 'user', text: message }]);
    this.draft = '';
    this.sending.set(true);
    this.error.set(null);
    this.scrollDown();
    this.service.chat(message).subscribe({
      next: (r) => {
        this.messages.update((list) => [...list, { from: 'assistant', text: r.reply }]);
        this.sending.set(false);
        this.scrollDown();
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(bookingErrorMessage(err));
        this.sending.set(false);
      },
    });
  }

  reset(): void {
    this.service.reset().subscribe({
      next: () => {
        this.messages.set([WELCOME]);
        this.error.set(null);
      },
      error: (err: HttpErrorResponse) => this.error.set(bookingErrorMessage(err)),
    });
  }

  private scrollDown(): void {
    setTimeout(() => {
      const el = this.log()?.nativeElement;
      if (el) {
        el.scrollTop = el.scrollHeight;
      }
    });
  }
}
