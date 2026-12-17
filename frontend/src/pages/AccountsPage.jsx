import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import StatusBadge from '../components/StatusBadge';
import { formatDateTime, formatMoney, shortId } from '../lib/format';

const EMPTY_FORM = { name: '', accountType: 'SAVINGS', currency: 'USD' };

export default function AccountsPage() {
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [form, setForm] = useState(EMPTY_FORM);
  const [formError, setFormError] = useState('');
  const [creating, setCreating] = useState(false);
  const [copiedId, setCopiedId] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/accounts');
      setAccounts(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load accounts'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const totalBalance = accounts.reduce((sum, account) => sum + Number(account.balance || 0), 0);

  const handleCreate = async (event) => {
    event.preventDefault();
    setFormError('');
    setCreating(true);
    try {
      await api.post('/accounts', {
        name: form.name.trim(),
        accountType: form.accountType,
        currency: form.currency.trim().toUpperCase(),
      });
      setForm(EMPTY_FORM);
      await load();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not create account'));
    } finally {
      setCreating(false);
    }
  };

  const copyId = async (id) => {
    try {
      await navigator.clipboard.writeText(id);
      setCopiedId(id);
      setTimeout(() => setCopiedId(''), 1500);
    } catch {
      setCopiedId('');
    }
  };

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Accounts</h1>
          <p className="muted">Open additional accounts and share your account ID to receive transfers.</p>
        </div>
        <div className="summary-card">
          <span className="muted">Total balance</span>
          <strong>{formatMoney(totalBalance)}</strong>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="page-loader">Loading accounts…</div>
      ) : (
        <div className="grid grid-2">
          {accounts.map((account) => (
            <article className="card account-card" key={account.id}>
              <div className="card-head">
                <div>
                  <h3>{account.name}</h3>
                  <span className="muted mono">{account.accountNumber}</span>
                </div>
                <StatusBadge status={account.accountType} />
              </div>
              <div className="account-balance">{formatMoney(account.balance, account.currency)}</div>
              <dl className="meta">
                <div>
                  <dt>Currency</dt>
                  <dd>{account.currency}</dd>
                </div>
                <div>
                  <dt>Status</dt>
                  <dd>{account.active ? 'Active' : 'Inactive'}</dd>
                </div>
                <div>
                  <dt>Opened</dt>
                  <dd>{formatDateTime(account.createdAt)}</dd>
                </div>
              </dl>
              <div className="account-id">
                <span className="muted">Account ID (share to receive money)</span>
                <div className="account-id-row">
                  <code className="mono" title={account.id}>
                    {shortId(account.id, 18)}
                  </code>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => copyId(account.id)}>
                    {copiedId === account.id ? 'Copied!' : 'Copy ID'}
                  </button>
                </div>
              </div>
            </article>
          ))}
          {accounts.length === 0 && <div className="empty">No accounts yet.</div>}
        </div>
      )}

      <form className="card form-card" onSubmit={handleCreate}>
        <h2>Open a new account</h2>
        {formError && <div className="alert alert-error">{formError}</div>}
        <div className="form-row">
          <label className="field">
            Account name
            <input
              type="text"
              required
              maxLength={100}
              placeholder="Travel Savings"
              value={form.name}
              onChange={(event) => setForm({ ...form, name: event.target.value })}
            />
          </label>
          <label className="field">
            Type
            <select
              value={form.accountType}
              onChange={(event) => setForm({ ...form, accountType: event.target.value })}
            >
              <option value="CHECKING">Checking</option>
              <option value="SAVINGS">Savings</option>
            </select>
          </label>
          <label className="field field-narrow">
            Currency
            <input
              type="text"
              required
              minLength={3}
              maxLength={3}
              pattern="[A-Za-z]{3}"
              value={form.currency}
              onChange={(event) => setForm({ ...form, currency: event.target.value.toUpperCase() })}
            />
          </label>
        </div>
        <button type="submit" className="btn btn-primary" disabled={creating}>
          {creating ? 'Creating…' : 'Create account'}
        </button>
      </form>
    </section>
  );
}
