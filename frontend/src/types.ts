export type PaymentStatus =
  | 'INITIATED'
  | 'PROCESSING'
  | 'SUCCESS'
  | 'FAILED'
  | 'APPROVED'
  | 'REJECTED';

export type RefundStatus = 'INITIATED' | 'SUCCESS' | 'FAILED';

export type Role = 'ROLE_CUSTOMER' | 'ROLE_MERCHANT';

export interface UserProfile {
  id: string;
  username: string;
  email: string;
  role: Role;
}

export interface PaymentResponse {
  paymentId: string;
  paymentReference: string;
  amount: number;
  currency: string;
  status: PaymentStatus;
}

export interface CreatePaymentRequest {
  customerId: number;
  merchantId: number;
  amount: number;
  currency: string;
  paymentMethod: string;
}

export interface ProcessPaymentResponse {
  paymentId: string;
  status: PaymentStatus;
  message: string;
}

export interface RefundResponse {
  id: string;
  refundReference: string;
  paymentId: string;
  amount: number;
  status: RefundStatus;
  reason?: string;
  createdAt: string;
}

export interface CreateRefundRequest {
  amount: number;
  reason?: string;
}

export interface PaymentAuditResponse {
  id: string;
  paymentId: string;
  eventType: string;
  previousStatus?: PaymentStatus | null;
  newStatus?: PaymentStatus | null;
  actor: string;
  details?: string;
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  first: boolean;
  last: boolean;
}

export interface PaymentFilterParams {
  customerId?: string;
  merchantId?: string;
  status?: PaymentStatus | '';
  currency?: string;
  page?: number;
  size?: number;
  sort?: string;
}
