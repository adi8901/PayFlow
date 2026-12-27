import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Play, RefreshCw, RotateCcw } from 'lucide-react';
import { extractApiError, paymentsApi } from '../api/client';
import { StatusBadge } from '../components/StatusBadge';
import type { PaymentAuditResponse, PaymentResponse, RefundResponse } from '../types';

export const PaymentDetailsPage: React.FC = () => {
  const { paymentId } = useParams<{ paymentId: string }>();

  const [payment, setPayment] = useState<PaymentResponse | null>(null);
  const [refunds, setRefunds] = useState<RefundResponse[]>([]);
  const [auditLogs, setAuditLogs] = useState<PaymentAuditResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionMessage, setActionMessage] = useState<string | null>(null);
  const [processing, setProcessing] = useState(false);

  const [refundAmount, setRefundAmount] = useState('');
  const [refundReason, setRefundReason] = useState('');
  const [refundSubmitting, setRefundSubmitting] = useState(false);

  const loadDetails = useCallback(async () => {
    if (!paymentId) return;
    setLoading(true);
    setError(null);
    try {
      const [p, r, a] = await Promise.all([
        paymentsApi.getPayment(paymentId),
        paymentsApi.getRefunds(paymentId),
        paymentsApi.getAuditHistory(paymentId),
      ]);
      setPayment(p);
      setRefunds(r);
      setAuditLogs(a);
    } catch (err) {
      setError(extractApiError(err, 'Unable to load payment details.'));
    } finally {
      setLoading(false);
    }
  }, [paymentId]);

  useEffect(() => {
    loadDetails();
  }, [loadDetails]);

  const handleProcess = async () => {
    if (!paymentId) return;
    setError(null);
    setActionMessage(null);
    setProcessing(true);
    try {
      const res = await paymentsApi.processPayment(paymentId);
      setActionMessage(`${res.message} (status: ${res.status})`);
      await loadDetails();
    } catch (err) {
      setError(extractApiError(err, 'Payment processing failed.'));
    } finally {
      setProcessing(false);
    }
  };

  const handleRefund = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!paymentId) return;
    setError(null);
    setActionMessage(null);
    setRefundSubmitting(true);
    try {
      const res = await paymentsApi.createRefund(paymentId, {
        amount: Number(refundAmount),
        reason: refundReason.trim() || undefined,
      });
      setActionMessage(`Refund ${res.refundReference} completed with status ${res.status}.`);
      setRefundAmount('');
      setRefundReason('');
      await loadDetails();
    } catch (err) {
      setError(extractApiError(err, 'Refund request failed.'));
    } finally {
      setRefundSubmitting(false);
    }
  };

  if (loading) {
    return <div className="loading-state">Loading payment details...</div>;
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <Link to="/" className="link-primary" style={{ display: 'inline-flex', alignItems: 'center', gap: 6, marginBottom: 8 }}>
            <ArrowLeft size={16} />
            Back to dashboard
          </Link>
          <h1>{payment ? payment.paymentReference : 'Payment Details'}</h1>
          <p className="mono">{paymentId}</p>
        </div>

        <div style={{ display: 'flex', gap: 10 }}>
          <button type="button" className="btn btn-secondary" onClick={loadDetails}>
            <RefreshCw size={15} />
            Refresh
          </button>
          {payment?.status === 'INITIATED' && (
            <button type="button" className="btn btn-primary" onClick={handleProcess} disabled={processing}>
              <Play size={15} />
              {processing ? 'Processing...' : 'Process Payment'}
            </button>
          )}
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {actionMessage && <div className="alert alert-success">{actionMessage}</div>}

      {payment && (
        <>
          <div className="details-grid">
            <div className="card">
              <h2 style={{ fontSize: '1.1rem', marginBottom: 16 }}>Summary</h2>
              <div className="kv-list">
                <span className="kv-key">Reference</span>
                <span className="mono">{payment.paymentReference}</span>
                <span className="kv-key">Amount</span>
                <strong>
                  {Number(payment.amount).toLocaleString(undefined, { minimumFractionDigits: 2 })} {payment.currency}
                </strong>
                <span className="kv-key">Status</span>
                <span>
                  <StatusBadge status={payment.status} />
                </span>
              </div>
            </div>

            <div className="card">
              <h2 style={{ fontSize: '1.1rem', marginBottom: 16, display: 'flex', alignItems: 'center', gap: 8 }}>
                <RotateCcw size={17} />
                Issue Refund
              </h2>
              {payment.status !== 'SUCCESS' ? (
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>
                  Only payments in <strong>SUCCESS</strong> state can be refunded (current status: {payment.status}).
                </p>
              ) : (
                <form className="form-grid" onSubmit={handleRefund}>
                  <div className="form-group">
                    <label htmlFor="refundAmount">Refund Amount ({payment.currency})</label>
                    <input
                      id="refundAmount"
                      className="input"
                      type="number"
                      step="0.01"
                      min="0.01"
                      max={payment.amount}
                      required
                      value={refundAmount}
                      onChange={(e) => setRefundAmount(e.target.value)}
                      placeholder="1000.00"
                    />
                  </div>
                  <div className="form-group">
                    <label htmlFor="refundReason">Reason (optional)</label>
                    <input
                      id="refundReason"
                      className="input"
                      value={refundReason}
                      onChange={(e) => setRefundReason(e.target.value)}
                      placeholder="Customer requested refund"
                    />
                  </div>
                  <button type="submit" className="btn btn-primary" disabled={refundSubmitting}>
                    {refundSubmitting ? 'Issuing refund...' : 'Submit Refund'}
                  </button>
                </form>
              )}
            </div>
          </div>

          <div className="details-grid">
            <div className="card">
              <h2 style={{ fontSize: '1.1rem', marginBottom: 16 }}>Refunds ({refunds.length})</h2>
              {refunds.length === 0 ? (
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>No refunds issued for this payment.</p>
              ) : (
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>Reference</th>
                        <th>Amount</th>
                        <th>Status</th>
                        <th>Reason</th>
                      </tr>
                    </thead>
                    <tbody>
                      {refunds.map((refund) => (
                        <tr key={refund.id}>
                          <td className="mono">{refund.refundReference}</td>
                          <td>{Number(refund.amount).toLocaleString(undefined, { minimumFractionDigits: 2 })}</td>
                          <td>
                            <StatusBadge status={refund.status} />
                          </td>
                          <td>{refund.reason || '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            <div className="card">
              <h2 style={{ fontSize: '1.1rem', marginBottom: 16 }}>Audit History ({auditLogs.length})</h2>
              {auditLogs.length === 0 ? (
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>No audit entries recorded yet.</p>
              ) : (
                <div className="timeline">
                  {auditLogs.map((entry) => (
                    <div key={entry.id} className="timeline-item">
                      <div className="timeline-head">
                        <strong style={{ fontSize: '0.9rem' }}>{entry.eventType}</strong>
                        {entry.newStatus && <StatusBadge status={entry.newStatus} />}
                      </div>
                      <div className="timeline-meta">
                        By {entry.actor} • {entry.createdAt ? new Date(entry.createdAt).toLocaleString() : '—'}
                      </div>
                      {entry.details && <div style={{ fontSize: '0.86rem', marginTop: 4 }}>{entry.details}</div>}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </>
      )}
    </div>
  );
};
