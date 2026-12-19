import { useEffect, useRef, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import StatusBadge from '../components/StatusBadge';
import { TRANSACTION_CATEGORIES, categoryLabel } from '../lib/finance';
import { formatMoney } from '../lib/format';

const EMPTY_FORM = {
  sourceAccountId: '',
  destinationAccountId: '',
  amount: '',
  description: '',
  category: 'UNCATEGORIZED',
  recurring: false,
};

function newIdempotencyKey() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `key-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export default function TransferPage() {
  const [accounts, setAccounts] = useState([]);
  const [form, setForm] = useState(EMPTY_FORM);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const pendingKey = useRef(null);

  const loadAccounts = async () => {
    try {
      const res = await api.get('/accounts');
      setAccounts(res.data);
      setForm((prev) => ({
        ...prev,
        sourceAccountId: prev.sourceAccountId || res.data[0]?.id || '',
      }));
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load accounts'));
    }
  };

  useEffect(() => {
    loadAccounts();
  }, []);

  const sourceAccount = accounts.find((account) => account.id === form.sourceAccountId);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setResult(null);
    setSubmitting(true);

    // Reuse the same key for retries after network/5xx failures so the backend
    // can deduplicate the transfer. Definitive 4xx rejections reset the key.
    if (!pendingKey.current) {
      pendingKey.current = newIdempotencyKey();
    }
    const key = pendingKey.current;

    try {
      const res = await api.post(
        '/transfers',
        {
          sourceAccountId: form.sourceAccountId,
          destinationAccountId: form.destinationAccountId.trim(),
          amount: form.amount,
          description: form.description.trim() || null,
          category: form.category,
          recurring: form.recurring,
        },
        { headers: { 'Idempotency-Key': key } },
      );
      pendingKey.current = null;
      setResult({ ...res.data, sentKey: key });
      setForm((prev) => ({ ...prev, amount: '', description: '' }));
      await loadAccounts();
    } catch (err) {
      const status = err?.response?.status;
      if (status && status < 500) {
        pendingKey.current = null;
      }
      setError(extractErrorMessage(err, 'Transfer failed'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Send money</h1>
          <p className="muted">
            Transfers are atomic, double-entry, and idempotent. Retries of the same request are never applied twice.
          </p>
        </div>
      </div>

      <div className="grid grid-2 align-start">
        <form className="card form-card" onSubmit={handleSubmit}>
          <h2>New transfer</h2>
          {error && <div className="alert alert-error">{error}</div>}

          <label className="field">
            From account
            <select
              required
              value={form.sourceAccountId}
              onChange={(event) => setForm({ ...form, sourceAccountId: event.target.value })}
            >
              {accounts.length === 0 && <option value="">No accounts available</option>}
              {accounts.map((account) => (
                <option key={account.id} value={account.id}>
                  {account.name} · {account.accountNumber} · {formatMoney(account.balance, account.currency)}
                </option>
              ))}
            </select>
          </label>

          <label className="field">
            To account ID
            <input
              type="text"
              required
              className="mono"
              placeholder="Paste the destination account UUID"
              value={form.destinationAccountId}
              onChange={(event) => setForm({ ...form, destinationAccountId: event.target.value })}
            />
          </label>

          <div className="form-row">
            <label className="field">
              Amount {sourceAccount ? `(${sourceAccount.currency})` : ''}
              <input
                type="number"
                required
                min="0.01"
                step="0.01"
                placeholder="25.00"
                value={form.amount}
                onChange={(event) => setForm({ ...form, amount: event.target.value })}
              />
            </label>
            <label className="field">
              Description
              <input
                type="text"
                maxLength={255}
                placeholder="Dinner split"
                value={form.description}
                onChange={(event) => setForm({ ...form, description: event.target.value })}
              />
            </label>
          </div>

          <div className="form-row">
            <label className="field">
              Category
              <select
                value={form.category}
                onChange={(event) => setForm({ ...form, category: event.target.value })}
              >
                {TRANSACTION_CATEGORIES.map((category) => (
                  <option key={category} value={category}>
                    {categoryLabel(category)}
                  </option>
                ))}
              </select>
            </label>
            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={form.recurring}
                onChange={(event) => setForm({ ...form, recurring: event.target.checked })}
              />
              <span>
                Recurring payment
                <span className="muted small">Metadata only — does not schedule future transfers.</span>
              </span>
            </label>
          </div>

          <button type="submit" className="btn btn-primary" disabled={submitting || accounts.length === 0}>
            {submitting ? 'Processing…' : 'Send transfer'}
          </button>
          <p className="muted small">
            Each attempt sends an <code>Idempotency-Key</code> header. If a request fails because of a network error or
            server error, clicking send again reuses the same key.
          </p>
        </form>

        <div className="stack">
          {result && (
            <article className="card result-card">
              <div className="card-head">
                <h2>Transfer posted</h2>
                <StatusBadge status={result.status} />
              </div>
              <div className="account-balance">{formatMoney(result.amount, result.currency)}</div>
              <dl className="meta meta-vertical">
                <div>
                  <dt>Reference</dt>
                  <dd className="mono">{result.reference}</dd>
                </div>
                <div>
                  <dt>Category</dt>
                  <dd>
                    {categoryLabel(result.category)}
                    {result.recurring ? ' · Recurring' : ''}
                  </dd>
                </div>
                <div>
                  <dt>Source balance after</dt>
                  <dd>{formatMoney(result.sourceBalanceAfter, result.currency)}</dd>
                </div>
                <div>
                  <dt>Idempotency key</dt>
                  <dd className="mono small">{result.sentKey}</dd>
                </div>
                <div>
                  <dt>Result</dt>
                  <dd>{result.replayed ? 'Replayed — original transaction returned' : 'Newly processed'}</dd>
                </div>
              </dl>
              {result.alerts?.length > 0 && (
                <div className="alert alert-warning">
                  <strong>Fraud screening raised {result.alerts.length} alert(s):</strong>
                  <ul>
                    {result.alerts.map((alert) => (
                      <li key={alert.id}>
                        {alert.ruleCode} · {alert.severity} — {alert.message}
                      </li>
                    ))}
                  </ul>
                  <span className="small">Transactions with HIGH severity alerts are marked FLAGGED for admin review.</span>
                </div>
              )}
            </article>
          )}

          <article className="card info-card">
            <h3>How money moves</h3>
            <ol className="steps">
              <li>Redis lock is acquired for the idempotency key.</li>
              <li>Both account rows are locked in a deterministic order.</li>
              <li>The balance is computed from the ledger and checked.</li>
              <li>Fraud rules screen the outgoing transfer.</li>
              <li>A balanced DEBIT + CREDIT transaction is committed atomically.</li>
            </ol>
          </article>
        </div>
      </div>
    </section>
  );
}
