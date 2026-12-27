import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, KeyRound, RefreshCw } from 'lucide-react';
import { extractApiError, paymentsApi } from '../api/client';

function generateIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `pay-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const CreatePaymentPage: React.FC = () => {
  const navigate = useNavigate();
  const [customerId, setCustomerId] = useState('101');
  const [merchantId, setMerchantId] = useState('5001');
  const [amount, setAmount] = useState('5000.00');
  const [currency, setCurrency] = useState('INR');
  const [paymentMethod, setPaymentMethod] = useState('CARD');
  const [idempotencyKey, setIdempotencyKey] = useState(generateIdempotencyKey);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setNotice(null);
    setSubmitting(true);
    try {
      const { payment, replayed } = await paymentsApi.createPayment(
        {
          customerId: Number(customerId),
          merchantId: Number(merchantId),
          amount: Number(amount),
          currency: currency.toUpperCase(),
          paymentMethod,
        },
        idempotencyKey
      );

      if (replayed) {
        setNotice(`Idempotent replay detected! Returned existing payment ${payment.paymentReference} without duplicating.`);
      } else {
        navigate(`/payments/${payment.paymentId}`);
      }
    } catch (err) {
      setError(extractApiError(err, 'Failed to create payment.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <Link to="/" className="link-primary" style={{ display: 'inline-flex', alignItems: 'center', gap: 6, marginBottom: 8 }}>
            <ArrowLeft size={16} />
            Back to dashboard
          </Link>
          <h1>Create Payment</h1>
          <p>Amounts over 10,000 are automatically flagged as REJECTED by the Fraud Service.</p>
        </div>
      </div>

      <div className="card" style={{ maxWidth: 680 }}>
        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-info">{notice}</div>}

        <form className="form-grid" onSubmit={handleSubmit}>
          <div className="form-row">
            <div className="form-group">
              <label htmlFor="customerId">Customer ID</label>
              <input
                id="customerId"
                className="input"
                type="number"
                required
                min={1}
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
              />
            </div>

            <div className="form-group">
              <label htmlFor="merchantId">Merchant ID</label>
              <input
                id="merchantId"
                className="input"
                type="number"
                required
                min={1}
                value={merchantId}
                onChange={(e) => setMerchantId(e.target.value)}
              />
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label htmlFor="amount">Amount</label>
              <input
                id="amount"
                className="input"
                type="number"
                step="0.01"
                min="0.01"
                required
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
              />
            </div>

            <div className="form-group">
              <label htmlFor="currency">Currency</label>
              <select id="currency" className="select" value={currency} onChange={(e) => setCurrency(e.target.value)}>
                <option value="INR">INR</option>
                <option value="USD">USD</option>
                <option value="EUR">EUR</option>
                <option value="GBP">GBP</option>
              </select>
            </div>

            <div className="form-group">
              <label htmlFor="paymentMethod">Payment Method</label>
              <select
                id="paymentMethod"
                className="select"
                value={paymentMethod}
                onChange={(e) => setPaymentMethod(e.target.value)}
              >
                <option value="CARD">CARD</option>
                <option value="UPI">UPI</option>
                <option value="NET_BANKING">NET_BANKING</option>
                <option value="WALLET">WALLET</option>
              </select>
            </div>
          </div>

          <div className="form-group">
            <label htmlFor="idempotencyKey" style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              <KeyRound size={15} />
              Idempotency-Key Header
            </label>
            <div style={{ display: 'flex', gap: 8 }}>
              <input
                id="idempotencyKey"
                className="input mono"
                value={idempotencyKey}
                onChange={(e) => setIdempotencyKey(e.target.value)}
                placeholder="Unique request key"
              />
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setIdempotencyKey(generateIdempotencyKey())}
                title="Generate new key"
              >
                <RefreshCw size={15} />
              </button>
            </div>
          </div>

          <div style={{ display: 'flex', gap: 10, paddingTop: 6 }}>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Submitting...' : 'Create Payment'}
            </button>
            <Link to="/" className="btn btn-secondary">
              Cancel
            </Link>
          </div>
        </form>
      </div>
    </div>
  );
};
