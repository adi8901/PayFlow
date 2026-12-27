import React from 'react';
import type { PaymentStatus, RefundStatus } from '../types';

export const StatusBadge: React.FC<{ status: PaymentStatus | RefundStatus }> = ({ status }) => {
  let cls = 'badge-info';
  if (status === 'SUCCESS' || status === 'APPROVED') cls = 'badge-success';
  else if (status === 'FAILED' || status === 'REJECTED') cls = 'badge-danger';
  else if (status === 'PROCESSING' || status === 'INITIATED') cls = 'badge-warning';

  return <span className={`badge ${cls}`}>{status}</span>;
};
