import axios, { AxiosError } from 'axios';
import type {
  CreatePaymentRequest,
  CreateRefundRequest,
  PageResponse,
  PaymentAuditResponse,
  PaymentFilterParams,
  PaymentResponse,
  ProcessPaymentResponse,
  RefundResponse,
  Role,
  UserProfile,
} from '../types';

export const TOKEN_KEY = 'payflow_access_token';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    if (error.response?.status === 401 && !window.location.pathname.startsWith('/login')) {
      localStorage.removeItem(TOKEN_KEY);
      window.location.href = '/login';
    }
    return Promise.reject(error);
  }
);

export function extractApiError(error: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as
      | { message?: string; error?: string; errors?: Record<string, string> }
      | string
      | undefined;
    if (typeof data === 'string' && data.trim()) {
      return data;
    }
    if (data && typeof data === 'object') {
      if (data.errors && Object.keys(data.errors).length > 0) {
        return Object.entries(data.errors)
          .map(([field, msg]) => `${field}: ${msg}`)
          .join(', ');
      }
      if (data.message) return data.message;
      if (data.error) return data.error;
    }
    if (error.response?.status === 429) {
      return 'Rate limit exceeded (HTTP 429). Please wait a moment and try again.';
    }
    if (error.response?.status === 503) {
      return 'Payment gateway is temporarily unavailable (HTTP 503).';
    }
    return error.message || fallback;
  }
  return fallback;
}

export const authApi = {
  async login(username: string, password: string): Promise<string> {
    const res = await api.post<{ accessToken: string }>('/auth/login', { username, password });
    return res.data.accessToken;
  },
  async register(payload: { username: string; email: string; password: string; role: Role }): Promise<string> {
    const res = await api.post<string>('/auth/register', payload);
    return res.data;
  },
  async getCurrentUser(): Promise<UserProfile> {
    const res = await api.get<UserProfile>('/users/me');
    return res.data;
  },
};

export const paymentsApi = {
  async searchPayments(params: PaymentFilterParams): Promise<PageResponse<PaymentResponse>> {
    const query: Record<string, string | number> = {
      page: params.page ?? 0,
      size: params.size ?? 10,
      sort: params.sort ?? 'createdAt,desc',
    };
    if (params.customerId) query.customerId = params.customerId;
    if (params.merchantId) query.merchantId = params.merchantId;
    if (params.status) query.status = params.status;
    if (params.currency) query.currency = params.currency.toUpperCase();
    const res = await api.get<PageResponse<PaymentResponse>>('/payments', { params: query });
    return res.data;
  },
  async getPayment(paymentId: string): Promise<PaymentResponse> {
    const res = await api.get<PaymentResponse>(`/payments/${paymentId}`);
    return res.data;
  },
  async createPayment(
    payload: CreatePaymentRequest,
    idempotencyKey?: string
  ): Promise<{ payment: PaymentResponse; replayed: boolean }> {
    const headers: Record<string, string> = {};
    if (idempotencyKey?.trim()) {
      headers['Idempotency-Key'] = idempotencyKey.trim();
    }
    const res = await api.post<PaymentResponse>('/payments', payload, { headers });
    const replayed = String(res.headers['x-idempotency-replayed']).toLowerCase() === 'true';
    return { payment: res.data, replayed };
  },
  async processPayment(paymentId: string): Promise<ProcessPaymentResponse> {
    const res = await api.post<ProcessPaymentResponse>(`/payments/${paymentId}/process`);
    return res.data;
  },
  async getRefunds(paymentId: string): Promise<RefundResponse[]> {
    const res = await api.get<RefundResponse[]>(`/payments/${paymentId}/refunds`);
    return res.data;
  },
  async createRefund(paymentId: string, payload: CreateRefundRequest): Promise<RefundResponse> {
    const res = await api.post<RefundResponse>(`/payments/${paymentId}/refunds`, payload);
    return res.data;
  },
  async getAuditHistory(paymentId: string): Promise<PaymentAuditResponse[]> {
    const res = await api.get<PaymentAuditResponse[]>(`/payments/${paymentId}/audit`);
    return res.data;
  },
};

export default api;
