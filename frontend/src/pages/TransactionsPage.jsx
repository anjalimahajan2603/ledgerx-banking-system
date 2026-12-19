import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import StatusBadge from '../components/StatusBadge';
import { TRANSACTION_CATEGORIES, categoryLabel } from '../lib/finance';
import { formatDateTime, formatMoney } from '../lib/format';

export default function TransactionsPage() {
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [updateError, setUpdateError] = useState('');
  const [editingId, setEditingId] = useState('');
  const [editForm, setEditForm] = useState({ category: 'UNCATEGORIZED', recurring: false });
  const [savingId, setSavingId] = useState('');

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

  const startEdit = (transaction) => {
    setUpdateError('');
    setEditingId(transaction.id);
    setEditForm({
      category: transaction.category || 'UNCATEGORIZED',
      recurring: Boolean(transaction.recurring),
    });
  };

  const cancelEdit = () => {
    setEditingId('');
    setUpdateError('');
  };

  const saveEdit = async (transactionId) => {
    setSavingId(transactionId);
    setUpdateError('');
    try {
      const res = await api.patch(`/transactions/${transactionId}`, editForm);
      setTransactions((prev) => prev.map((tx) => (tx.id === transactionId ? res.data : tx)));
      setEditingId('');
    } catch (err) {
      setUpdateError(extractErrorMessage(err, 'Could not update transaction details'));
    } finally {
      setSavingId('');
    }
  };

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
      {updateError && <div className="alert alert-error">{updateError}</div>}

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
                <span className="badge badge-muted">{categoryLabel(transaction.category)}</span>
                {transaction.recurring && <span className="badge badge-info">Recurring</span>}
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
            {transaction.editable &&
              (editingId === transaction.id ? (
                <div className="transaction-edit">
                  <div className="form-row">
                    <label className="field">
                      Category
                      <select
                        value={editForm.category}
                        onChange={(event) => setEditForm({ ...editForm, category: event.target.value })}
                      >
                        {TRANSACTION_CATEGORIES.map((category) => (
                          <option key={category} value={category}>
                            {categoryLabel(category)}
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="checkbox-field checkbox-inline">
                      <input
                        type="checkbox"
                        checked={editForm.recurring}
                        onChange={(event) => setEditForm({ ...editForm, recurring: event.target.checked })}
                      />
                      <span>Recurring</span>
                    </label>
                  </div>
                  <div className="button-row">
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => saveEdit(transaction.id)}
                      disabled={savingId === transaction.id}
                    >
                      {savingId === transaction.id ? 'Saving…' : 'Save details'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={cancelEdit}
                      disabled={savingId === transaction.id}
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              ) : (
                <div className="button-row">
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => startEdit(transaction)}>
                    Edit category
                  </button>
                </div>
              ))}
          </article>
        ))}
      </div>
    </section>
  );
}
