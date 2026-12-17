import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import StatusBadge from '../components/StatusBadge';
import { formatDateTime, formatMoney } from '../lib/format';

export default function TransactionsPage() {
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/transactions', { params: { limit: 100 } });
      setTransactions(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load transactions'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Transaction history</h1>
          <p className="muted">Every transaction lists all ledger postings, so you can verify that debits equal credits.</p>
        </div>
        <button type="button" className="btn btn-ghost" onClick={load} disabled={loading}>
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {!loading && transactions.length === 0 && <div className="empty">No transactions yet.</div>}

      <div className="stack">
        {transactions.map((transaction) => (
          <article className="card transaction-card" key={transaction.id}>
            <div className="card-head">
              <div>
                <span className="mono muted small">{transaction.reference}</span>
                <h3>{transaction.description}</h3>
              </div>
              <div className="badge-row">
                <span className="badge badge-muted">{transaction.type.replaceAll('_', ' ')}</span>
                <StatusBadge status={transaction.status} />
              </div>
            </div>
            <div className="muted small">{formatDateTime(transaction.createdAt)}</div>
            <ul className="postings">
              {transaction.entries.map((entry) => (
                <li key={`${transaction.id}-${entry.accountId}-${entry.direction}`}>
                  <span className={`posting-dir posting-${entry.direction.toLowerCase()}`}>{entry.direction}</span>
                  <span className="posting-account">
                    {entry.accountName} <span className="mono muted small">{entry.accountNumber}</span>
                  </span>
                  <span className="posting-amount">
                    {entry.direction === 'DEBIT' ? '−' : '+'}
                    {formatMoney(entry.amount, entry.currency)}
                  </span>
                </li>
              ))}
            </ul>
          </article>
        ))}
      </div>
    </section>
  );
}
