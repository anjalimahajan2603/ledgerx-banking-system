import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import BudgetPanel from '../components/BudgetPanel';
import FinanceOverview from '../components/FinanceOverview';
import SavingsGoalsPanel from '../components/SavingsGoalsPanel';
import { CURRENCIES, currentMonth } from '../lib/finance';

export default function PersonalFinancePage() {
  const [currency, setCurrency] = useState('USD');
  const [month, setMonth] = useState(currentMonth());
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshTick, setRefreshTick] = useState(0);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/personal-finance/dashboard', {
        params: { month, currency },
      });
      setDashboard(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load financial overview'));
      setDashboard(null);
    } finally {
      setLoading(false);
    }
  }, [month, currency]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard, refreshTick]);

  const refreshAfterChange = () => {
    setRefreshTick((tick) => tick + 1);
  };

  const currencyOptions = CURRENCIES.includes(currency) ? CURRENCIES : [currency, ...CURRENCIES];

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Personal finance</h1>
          <p className="muted">
            Understand your monthly cash flow, set category budgets, and plan savings goals — all derived from your
            ledger.
          </p>
        </div>
        <div className="finance-controls">
          <label className="field field-inline">
            Month
            <input
              type="month"
              value={month}
              onChange={(event) => setMonth(event.target.value || currentMonth())}
            />
          </label>
          <label className="field field-inline">
            Currency
            <select value={currency} onChange={(event) => setCurrency(event.target.value)}>
              {currencyOptions.map((code) => (
                <option key={code} value={code}>
                  {code}
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            className="btn btn-ghost"
            onClick={loadDashboard}
            disabled={loading}
          >
            {loading ? 'Refreshing…' : 'Refresh'}
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {loading && !dashboard ? (
        <div className="page-loader">Loading financial overview…</div>
      ) : (
        dashboard && <FinanceOverview dashboard={dashboard} />
      )}

      <div className="grid grid-2 align-start">
        <BudgetPanel currency={currency} month={month} onChanged={refreshAfterChange} />
        <SavingsGoalsPanel currency={currency} onChanged={refreshAfterChange} />
      </div>

      <article className="card info-card">
        <h3>How personal finance works here</h3>
        <ol className="steps">
          <li>Income and spending are calculated from your real ledger postings for the selected month and currency.</li>
          <li>Internal transfers between your own accounts net out and do not inflate spending.</li>
          <li>Budgets and savings goals are planning metadata — they never change account balances.</li>
          <li>Use the category and recurring fields on transfers and transaction history to keep reporting tidy.</li>
        </ol>
      </article>
    </section>
  );
}
