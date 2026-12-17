import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import StatusBadge from '../components/StatusBadge';
import { formatDateTime, formatMoney, shortId } from '../lib/format';

const TABS = [
  { id: 'audit', label: 'Audit log' },
  { id: 'alerts', label: 'Fraud alerts' },
  { id: 'accounts', label: 'Accounts' },
  { id: 'users', label: 'Users' },
];

export default function AdminPage() {
  const [tab, setTab] = useState('audit');
  const [auditLogs, setAuditLogs] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [users, setUsers] = useState([]);
  const [fundAmounts, setFundAmounts] = useState({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadAudit = useCallback(async () => {
    const res = await api.get('/admin/audit-logs', { params: { limit: 200 } });
    setAuditLogs(res.data);
  }, []);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [alertsRes, accountsRes, usersRes] = await Promise.all([
        api.get('/admin/fraud-alerts'),
        api.get('/admin/accounts'),
        api.get('/admin/users'),
        loadAudit(),
      ]);
      setAlerts(alertsRes.data);
      setAccounts(accountsRes.data);
      setUsers(usersRes.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load admin data'));
    } finally {
      setLoading(false);
    }
  }, [loadAudit]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const updateAlert = async (alert, status) => {
    setError('');
    setNotice('');
    try {
      const res = await api.patch(`/admin/fraud-alerts/${alert.id}`, { status });
      setAlerts((prev) => prev.map((item) => (item.id === alert.id ? res.data : item)));
      setNotice(`Alert ${alert.ruleCode} marked ${status}.`);
      await loadAudit();
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not update alert'));
    }
  };

  const fundAccount = async (event, account) => {
    event.preventDefault();
    const amount = fundAmounts[account.id];
    if (!amount) return;
    setError('');
    setNotice('');
    try {
      const res = await api.post(`/admin/accounts/${account.id}/fund`, {
        amount,
        description: 'Admin dashboard funding',
      });
      setAccounts((prev) => prev.map((item) => (item.id === account.id ? res.data : item)));
      setFundAmounts((prev) => ({ ...prev, [account.id]: '' }));
      setNotice(`Funded ${account.accountNumber} with ${formatMoney(amount, account.currency)}.`);
      await loadAudit();
    } catch (err) {
      setError(extractErrorMessage(err, 'Funding failed'));
    }
  };

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Admin console</h1>
          <p className="muted">Audit trail, fraud review queue, account funding and user overview.</p>
        </div>
        <button type="button" className="btn btn-ghost" onClick={loadAll} disabled={loading}>
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div className="tabs" role="tablist">
        {TABS.map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            className={`tab ${tab === item.id ? 'tab-active' : ''}`}
            onClick={() => setTab(item.id)}
          >
            {item.label}
            {item.id === 'alerts' && alerts.filter((alert) => alert.status === 'OPEN').length > 0 && (
              <span className="tab-count">{alerts.filter((alert) => alert.status === 'OPEN').length}</span>
            )}
          </button>
        ))}
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {notice && <div className="alert alert-success">{notice}</div>}

      {loading ? (
        <div className="page-loader">Loading admin data…</div>
      ) : (
        <>
          {tab === 'audit' && (
            <div className="table-wrap card">
              <table className="table">
                <thead>
                  <tr>
                    <th>Time</th>
                    <th>Actor</th>
                    <th>Action</th>
                    <th>Entity</th>
                    <th>Details</th>
                  </tr>
                </thead>
                <tbody>
                  {auditLogs.map((log) => (
                    <tr key={log.id}>
                      <td className="nowrap">{formatDateTime(log.createdAt)}</td>
                      <td>{log.actorEmail || 'system'}</td>
                      <td>
                        <span className="badge badge-info">{log.action}</span>
                      </td>
                      <td className="mono small">
                        {log.entityType || '—'}
                        {log.entityId ? ` · ${shortId(log.entityId)}` : ''}
                      </td>
                      <td>{log.details}</td>
                    </tr>
                  ))}
                  {auditLogs.length === 0 && (
                    <tr>
                      <td colSpan={5} className="muted">
                        No audit events yet.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'alerts' && (
            <div className="stack">
              {alerts.length === 0 && <div className="empty">No fraud alerts have been raised.</div>}
              {alerts.map((alert) => (
                <article className="card alert-card" key={alert.id}>
                  <div className="card-head">
                    <div>
                      <h3>{alert.ruleCode}</h3>
                      <span className="muted small">
                        {formatDateTime(alert.createdAt)}
                        {alert.transactionReference ? ` · ${alert.transactionReference}` : ''}
                      </span>
                    </div>
                    <div className="badge-row">
                      <StatusBadge status={alert.severity} />
                      <StatusBadge status={alert.status} />
                    </div>
                  </div>
                  <p>{alert.message}</p>
                  <div className="button-row">
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      disabled={alert.status === 'REVIEWED'}
                      onClick={() => updateAlert(alert, 'REVIEWED')}
                    >
                      Mark reviewed
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      disabled={alert.status === 'DISMISSED'}
                      onClick={() => updateAlert(alert, 'DISMISSED')}
                    >
                      Dismiss
                    </button>
                    {alert.status !== 'OPEN' && (
                      <button type="button" className="btn btn-ghost btn-sm" onClick={() => updateAlert(alert, 'OPEN')}>
                        Reopen
                      </button>
                    )}
                  </div>
                </article>
              ))}
            </div>
          )}

          {tab === 'accounts' && (
            <div className="table-wrap card">
              <table className="table">
                <thead>
                  <tr>
                    <th>Owner</th>
                    <th>Account</th>
                    <th>Type</th>
                    <th>Balance</th>
                    <th>Fund account</th>
                  </tr>
                </thead>
                <tbody>
                  {accounts.map((account) => (
                    <tr key={account.id}>
                      <td>{account.ownerEmail}</td>
                      <td>
                        <div>{account.name}</div>
                        <span className="mono muted small">{account.accountNumber}</span>
                      </td>
                      <td>
                        <StatusBadge status={account.accountType} />
                      </td>
                      <td className="nowrap">{formatMoney(account.balance, account.currency)}</td>
                      <td>
                        {account.accountType === 'SYSTEM' ? (
                          <span className="muted small">Treasury source</span>
                        ) : (
                          <form className="inline-form" onSubmit={(event) => fundAccount(event, account)}>
                            <input
                              type="number"
                              min="0.01"
                              step="0.01"
                              required
                              placeholder="Amount"
                              value={fundAmounts[account.id] || ''}
                              onChange={(event) =>
                                setFundAmounts((prev) => ({ ...prev, [account.id]: event.target.value }))
                              }
                            />
                            <button type="submit" className="btn btn-primary btn-sm">
                              Fund
                            </button>
                          </form>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'users' && (
            <div className="table-wrap card">
              <table className="table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Email</th>
                    <th>Role</th>
                    <th>Joined</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((user) => (
                    <tr key={user.id}>
                      <td>{user.fullName}</td>
                      <td>{user.email}</td>
                      <td>
                        <StatusBadge status={user.role} />
                      </td>
                      <td className="nowrap">{formatDateTime(user.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  );
}
