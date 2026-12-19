import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import ProgressBar from './ProgressBar';
import { formatDateOnly, formatPercent } from '../lib/finance';
import { formatMoney } from '../lib/format';

function dateInputValue(date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

function defaultTargetDate() {
  const date = new Date();
  date.setMonth(date.getMonth() + 6);
  return dateInputValue(date);
}

function emptyForm(currency) {
  return {
    title: '',
    targetAmount: '',
    currentAmount: '',
    currency,
    targetDate: defaultTargetDate(),
  };
}

export default function SavingsGoalsPanel({ currency, onChanged }) {
  const [goals, setGoals] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [form, setForm] = useState(() => emptyForm(currency));
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [plan, setPlan] = useState(null);
  const [planError, setPlanError] = useState('');
  const [planLoading, setPlanLoading] = useState(false);
  const [editingId, setEditingId] = useState('');
  const [editAmount, setEditAmount] = useState('');
  const [busyId, setBusyId] = useState('');

  useEffect(() => {
    setForm((prev) => ({ ...prev, currency }));
  }, [currency]);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/savings-goals');
      setGoals(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load savings goals'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const notifyChanged = async () => {
    await load();
    onChanged?.();
  };

  const handlePreviewPlan = async () => {
    setPlanError('');
    if (!form.targetAmount || !form.targetDate) {
      setPlanError('Enter a target amount and target date to preview a plan.');
      return;
    }
    setPlanLoading(true);
    try {
      const res = await api.get('/savings-goals/calculator', {
        params: {
          targetAmount: form.targetAmount,
          currentAmount: form.currentAmount || 0,
          targetDate: form.targetDate,
        },
      });
      setPlan(res.data);
    } catch (err) {
      setPlanError(extractErrorMessage(err, 'Could not calculate a savings plan'));
      setPlan(null);
    } finally {
      setPlanLoading(false);
    }
  };

  const handleCreate = async (event) => {
    event.preventDefault();
    setFormError('');
    setSaving(true);
    try {
      await api.post('/savings-goals', {
        title: form.title.trim(),
        targetAmount: Number(form.targetAmount),
        currentAmount: Number(form.currentAmount || 0),
        currency: form.currency.trim().toUpperCase(),
        targetDate: form.targetDate,
      });
      setForm(emptyForm(currency));
      setPlan(null);
      setPlanError('');
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not create savings goal'));
    } finally {
      setSaving(false);
    }
  };

  const handleUpdateAmount = async (goal) => {
    setBusyId(goal.id);
    setFormError('');
    try {
      await api.put(`/savings-goals/${goal.id}`, {
        title: goal.title,
        targetAmount: Number(goal.targetAmount),
        currentAmount: Number(editAmount),
        currency: goal.currency,
        targetDate: goal.targetDate,
      });
      setEditingId('');
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not update savings goal'));
    } finally {
      setBusyId('');
    }
  };

  const handleDelete = async (goalId) => {
    setBusyId(goalId);
    setFormError('');
    try {
      await api.delete(`/savings-goals/${goalId}`);
      if (editingId === goalId) setEditingId('');
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not delete savings goal'));
    } finally {
      setBusyId('');
    }
  };

  return (
    <article className="card finance-panel">
      <div className="card-head">
        <div>
          <h2>Savings goals</h2>
          <p className="muted small">Set targets and see the monthly amount needed to get there.</p>
        </div>
        <button type="button" className="btn btn-ghost btn-sm" onClick={load} disabled={loading}>
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {formError && <div className="alert alert-error">{formError}</div>}

      {loading ? (
        <div className="panel-loader">Loading savings goals…</div>
      ) : goals.length === 0 ? (
        <div className="empty compact">No savings goals yet. Create one below.</div>
      ) : (
        <div className="goal-list">
          {goals.map((goal) => {
            const remaining = Number(goal.plan?.remainingAmount || 0);
            const overdue = Boolean(goal.plan?.overdue) && remaining > 0;
            const reached = remaining === 0;
            const tone = overdue ? 'danger' : reached ? 'success' : 'primary';
            return (
              <div className={`budget-card ${overdue ? 'budget-over' : ''}`} key={goal.id}>
                <div className="goal-head">
                  <div>
                    <h3>{goal.title}</h3>
                    <span className="muted small">
                      {formatMoney(goal.currentAmount, goal.currency)} saved of{' '}
                      {formatMoney(goal.targetAmount, goal.currency)}
                    </span>
                  </div>
                  <div className="badge-row">
                    <span className="badge badge-muted">{goal.currency}</span>
                    {overdue && <span className="badge badge-danger">Past target date</span>}
                    {reached && <span className="badge badge-success">Goal reached</span>}
                  </div>
                </div>

                <ProgressBar value={goal.progressPercent} tone={tone} />
                <div className="budget-meta">
                  <span className="muted">{formatPercent(goal.progressPercent)} funded</span>
                  <span className="muted">Target {formatDateOnly(goal.targetDate)}</span>
                </div>
                <div className="goal-meta">
                  {reached ? (
                    <span className="muted small">Nothing left to save for this goal.</span>
                  ) : overdue ? (
                    <span className="small">
                      {formatMoney(goal.plan.monthlyRequired, goal.currency)} still needed to finish.
                    </span>
                  ) : (
                    <span className="small">
                      Save{' '}
                      <strong>{formatMoney(goal.plan.monthlyRequired, goal.currency)}</strong> / month for{' '}
                      {goal.plan.monthsRemaining} month{goal.plan.monthsRemaining === 1 ? '' : 's'}.
                    </span>
                  )}
                </div>

                {editingId === goal.id ? (
                  <div className="inline-edit">
                    <input
                      type="number"
                      min="0"
                      step="0.01"
                      aria-label="Current saved amount"
                      value={editAmount}
                      onChange={(event) => setEditAmount(event.target.value)}
                    />
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => handleUpdateAmount(goal)}
                      disabled={busyId === goal.id || editAmount === ''}
                    >
                      {busyId === goal.id ? 'Saving…' : 'Save'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => setEditingId('')}
                      disabled={busyId === goal.id}
                    >
                      Cancel
                    </button>
                  </div>
                ) : (
                  <div className="button-row">
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => {
                        setEditingId(goal.id);
                        setEditAmount(String(goal.currentAmount));
                      }}
                    >
                      Update saved
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => handleDelete(goal.id)}
                      disabled={busyId === goal.id}
                    >
                      {busyId === goal.id ? 'Deleting…' : 'Delete'}
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      <form className="inline-create" onSubmit={handleCreate}>
        <h3>New savings goal</h3>
        <div className="form-row">
          <label className="field">
            Goal title
            <input
              type="text"
              required
              maxLength={120}
              placeholder="Emergency fund"
              value={form.title}
              onChange={(event) => setForm({ ...form, title: event.target.value })}
            />
          </label>
          <label className="field">
            Target amount
            <input
              type="number"
              required
              min="0.01"
              step="0.01"
              placeholder="5000.00"
              value={form.targetAmount}
              onChange={(event) => setForm({ ...form, targetAmount: event.target.value, currentAmount: form.currentAmount })}
            />
          </label>
        </div>
        <div className="form-row">
          <label className="field">
            Already saved
            <input
              type="number"
              min="0"
              step="0.01"
              placeholder="0.00"
              value={form.currentAmount}
              onChange={(event) => setForm({ ...form, currentAmount: event.target.value })}
            />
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
          <label className="field">
            Target date
            <input
              type="date"
              required
              value={form.targetDate}
              onChange={(event) => setForm({ ...form, targetDate: event.target.value })}
            />
          </label>
        </div>

        {planError && <div className="alert alert-error">{planError}</div>}
        {plan && (
          <div className="plan-preview">
            {plan.overdue ? (
              <span>
                This target date has passed. Remaining amount:{' '}
                <strong>{formatMoney(plan.remainingAmount, form.currency)}</strong>.
              </span>
            ) : Number(plan.remainingAmount) === 0 ? (
              <span>This goal is already fully funded.</span>
            ) : (
              <span>
                Save <strong>{formatMoney(plan.monthlyRequired, form.currency)}</strong> per month for{' '}
                {plan.monthsRemaining} month{plan.monthsRemaining === 1 ? '' : 's'} to reach{' '}
                {formatMoney(form.targetAmount, form.currency)}.
              </span>
            )}
          </div>
        )}

        <div className="button-row">
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={handlePreviewPlan}
            disabled={planLoading}
          >
            {planLoading ? 'Calculating…' : 'Preview monthly plan'}
          </button>
          <button type="submit" className="btn btn-primary btn-sm" disabled={saving}>
            {saving ? 'Creating…' : 'Create goal'}
          </button>
        </div>
      </form>
    </article>
  );
}
