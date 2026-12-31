export type BookingStatus = 'PENDING_PAYMENT' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';
export type PaymentStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED';
export type TicketStatus = 'VALID' | 'USED' | 'CANCELLED';
export type PaymentOutcome = 'SUCCESS' | 'FAILURE';

export interface Booking {
  id: number;
  eventId: number;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
  status: BookingStatus;
  paymentId: number | null;
  createdAt: string;
}

export interface Payment {
  id: number;
  bookingId: number;
  amount: number;
  currency: string;
  status: PaymentStatus;
}

export interface Ticket {
  id: number;
  bookingId: number;
  catalogEventId: number;
  placeNumber: number;
  status: TicketStatus;
  verificationCode: string;
  issuedAt: string;
}

export const BOOKING_STATUS_LABEL: Record<BookingStatus, string> = {
  PENDING_PAYMENT: 'En attente de paiement',
  CONFIRMED: 'Confirmée',
  CANCELLED: 'Annulée',
  EXPIRED: 'Expirée',
};

export const TICKET_STATUS_LABEL: Record<TicketStatus, string> = {
  VALID: 'Valide',
  USED: 'Utilisé',
  CANCELLED: 'Annulé',
};
