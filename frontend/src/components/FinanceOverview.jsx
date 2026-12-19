import ProgressBar from './ProgressBar';
import { categoryLabel, formatPercent } from '../lib/finance';
import { formatMoney } from '../lib/format';

export default function FinanceOverview({ dashboard }) {
  const netTone = Number(dashboard.netSavings) < 0 ? 'negative' : 'positive';
  const breakdown = dashboard.spendingBreakdown || [];

  return (
    <div className="stack">
      <div className="summary-grid">
        <div className="summary-stat">
          <span className="muted small">Total balance · {dashboard.currency}</span>
          <strong className="summary-stat-value">
            {formatMoney(dashboard.totalBalance, dashboard.currency)}
          </strong>
        </div>
        <div className="summary-stat">
          <span className="muted small">Income · {dashboard.month}</span>
          <strong className="summary-stat-value positive">
            {formatMoney(dashboard.totalIncome, dashboard.currency)}
          </strong>
        </div>
        <div className="summary-stat">
          <span className="muted small">Spending · {dashboard.month}</span>
          <strong className="summary-stat-value">
            {formatMoney(dashboard.totalExpenses, dashboard.currency)}
          </strong>
        </div>
        <div className="summary-stat">
          <span className="muted small">Net savings · {dashboard.month}</span>
          <strong className={`summary-stat-value ${netTone}`}>
            {formatMoney(dashboard.netSavings, dashboard.currency)}
          </strong>
        </div>
      </div>

      <article className="card">
        <div className="card-head">
          <div>
            <h2>Spending breakdown</h2>
            <p className="muted small">Where your money went in {dashboard.month}.</p>
          </div>
          <span className="badge badge-muted">{dashboard.currency}</span>
        </div>

        {breakdown.length === 0 ? (
          <div className="empty compact">No spending recorded for this month and currency.</div>
        ) : (
          <div className="breakdown-list">
            {breakdown.map((item) => (
              <div className="breakdown-row" key={item.category}>
                <div className="breakdown-head">
                  <span>{categoryLabel(item.category)}</span>
                  <strong>{formatMoney(item.amount, dashboard.currency)}</strong>
                </div>
                <ProgressBar value={item.percentage} tone="primary" />
                <span className="muted small">{formatPercent(item.percentage)} of spending</span>
              </div>
            ))}
          </div>
        )}
      </article>
    </div>
  );
}
