import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Activity, CheckCircle2, CreditCard, PlusCircle, RefreshCw, Search, XCircle } from 'lucide-react';
import { extractApiError, paymentsApi } from '../api/client';
import { StatusBadge } from '../components/StatusBadge';
import type { PageResponse, PaymentResponse, PaymentStatus } from '../types';

export const DashboardPage: React.FC = () => {
  const [pageData, setPageData] = useState<PageResponse<PaymentResponse> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [customerId, setCustomerId] = useState('');
  const [merchantId, setMerchantId] = useState('');
  const [status, setStatus] = useState<PaymentStatus | ''>('');
  const [currency, setCurrency] = useState('');
  const [page, setPage] = useState(0);

  const fetchPayments = useCallback(async (targetPage = page) => {
    setLoading(true);
    setError(null);
    try {
      const data = await paymentsApi.searchPayments({
        customerId: customerId.trim() || undefined,
        merchantId: merchantId.trim() || undefined,
        status: status || undefined,
        currency: currency.trim() || undefined,
        page: targetPage,
        size: 10,
      });
      setPageData(data);
    } catch (err) {
      setError(extractApiError(err, 'Failed to load payments.'));
    } finally {
      setLoading(false);
    }
  }, [customerId, merchantId, status, currency, page]);

  useEffect(() => {
    fetchPayments(page);
  }, [fetchPayments, page]);

  const stats = useMemo(() => {
    const items = pageData?.content ?? [];
    const totalVolume = items.reduce((sum, p) => sum + Number(p.amount || 0), 0);
    const succeeded = items.filter((p) => p.status === 'SUCCESS' || p.status === 'APPROVED').length;
    const failed = items.filter((p) => p.status === 'FAILED' || p.status === 'REJECTED').length;
    return {
      totalElements: pageData?.totalElements ?? 0,
      pageVolume: totalVolume,
      succeeded,
      failed,
    };
  }, [pageData]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    if (page !== 0) {
      setPage(0);
    } else {
      fetchPayments(0);
    }
  };

  const handleReset = () => {
    setCustomerId('');
    setMerchantId('');
    setStatus('');
    setCurrency('');
    setPage(0);
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Payment Dashboard</h1>
          <p>Monitor payment volume, search transactions, and inspect lifecycle status.</p>
        </div>
        <div style={{ display: 'flex', gap: 10 }}>
          <button type="button" className="btn btn-secondary" onClick={() => fetchPayments(page)} disabled={loading}>
            <RefreshCw size={16} />
            Refresh
          </button>
          <Link to="/payments/new" className="btn btn-primary">
            <PlusCircle size={16} />
            New Payment
          </Link>
        </div>
      </div>

      <div className="stats-grid">
        <div className="stat-card">
          <div className="stat-label">
            <span>Total Payments</span>
            <CreditCard size={16} color="#2563eb" />
          </div>
          <div className="stat-value">{stats.totalElements}</div>
          <div className="stat-sub">Matching current filters</div>
        </div>

        <div className="stat-card">
          <div className="stat-label">
            <span>Page Volume</span>
            <Activity size={16} color="#4f46e5" />
          </div>
          <div className="stat-value">{stats.pageVolume.toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}</div>
          <div className="stat-sub">Across {pageData?.content.length ?? 0} displayed rows</div>
        </div>

        <div className="stat-card">
          <div className="stat-label">
            <span>Approved / Success</span>
            <CheckCircle2 size={16} color="#059669" />
          </div>
          <div className="stat-value">{stats.succeeded}</div>
          <div className="stat-sub">On current page</div>
        </div>

        <div className="stat-card">
          <div className="stat-label">
            <span>Rejected / Failed</span>
            <XCircle size={16} color="#dc2626" />
          </div>
          <div className="stat-value">{stats.failed}</div>
          <div className="stat-sub">On current page</div>
        </div>
      </div>

      <div className="card">
        <form className="filters-bar" onSubmit={handleSearch}>
          <div className="form-group">
            <label htmlFor="filter-customer">Customer ID</label>
            <input
              id="filter-customer"
              className="input"
              placeholder="e.g. 101"
              value={customerId}
              onChange={(e) => setCustomerId(e.target.value)}
            />
          </div>
          <div className="form-group">
            <label htmlFor="filter-merchant">Merchant ID</label>
            <input
              id="filter-merchant"
              className="input"
              placeholder="e.g. 5001"
              value={merchantId}
              onChange={(e) => setMerchantId(e.target.value)}
            />
          </div>
          <div className="form-group">
            <label htmlFor="filter-status">Status</label>
            <select
              id="filter-status"
              className="select"
              value={status}
              onChange={(e) => setStatus(e.target.value as PaymentStatus | '')}
            >
              <option value="">All statuses</option>
              <option value="INITIATED">INITIATED</option>
              <option value="PROCESSING">PROCESSING</option>
              <option value="APPROVED">APPROVED</option>
              <option value="SUCCESS">SUCCESS</option>
              <option value="REJECTED">REJECTED</option>
              <option value="FAILED">FAILED</option>
            </select>
          </div>
          <div className="form-group">
            <label htmlFor="filter-currency">Currency</label>
            <input
              id="filter-currency"
              className="input"
              placeholder="INR / USD"
              maxLength={3}
              value={currency}
              onChange={(e) => setCurrency(e.target.value.toUpperCase())}
            />
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="submit" className="btn btn-primary" style={{ flex: 1 }}>
              <Search size={15} />
              Filter
            </button>
            <button type="button" className="btn btn-secondary" onClick={handleReset}>
              Clear
            </button>
          </div>
        </form>

        {error && <div className="alert alert-error">{error}</div>}

        {loading ? (
          <div className="loading-state">Loading payments...</div>
        ) : !pageData || pageData.content.length === 0 ? (
          <div className="empty-state">
            <p>No payments found matching your filters.</p>
          </div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Reference</th>
                    <th>Payment ID</th>
                    <th>Amount</th>
                    <th>Currency</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {pageData.content.map((payment) => (
                    <tr key={payment.paymentId}>
                      <td className="mono">{payment.paymentReference}</td>
                      <td className="mono">{payment.paymentId.slice(0, 8)}...</td>
                      <td>{Number(payment.amount).toLocaleString(undefined, { minimumFractionDigits: 2 })}</td>
                      <td>{payment.currency}</td>
                      <td>
                        <StatusBadge status={payment.status} />
                      </td>
                      <td>
                        <Link className="link-primary" to={`/payments/${payment.paymentId}`}>
                          View details →
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="pagination">
              <span>
                Page {pageData.number + 1} of {Math.max(pageData.totalPages, 1)} ({pageData.totalElements} total)
              </span>
              <div className="pagination-controls">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={pageData.first}
                  onClick={() => setPage((prev) => Math.max(prev - 1, 0))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={pageData.last}
                  onClick={() => setPage((prev) => prev + 1)}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
};
