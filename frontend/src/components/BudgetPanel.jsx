import { useCallback, useEffect, useMemo, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import ProgressBar from './ProgressBar';
import { EXPENSE_CATEGORIES, categoryLabel, formatPercent } from '../lib/finance';
import { formatMoney } from '../lib/format';

export default function BudgetPanel({ currency, month, onChanged }) {
  const [budgets, setBudgets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [form, setForm] = useState({ category: EXPENSE_CATEGORIES[0], monthlyLimit: '' });
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [editingId, setEditingId] = useState('');
  const [editLimit, setEditLimit] = useState('');
  const [busyId, setBusyId] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/budgets', { params: { month, currency } });
      setBudgets(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load budgets'));
    } finally {
      setLoading(false);
    }
  }, [month, currency]);

  useEffect(() => {
    load();
  }, [load]);

  const usedCategories = useMemo(() => new Set(budgets.map((budget) => budget.category)), [budgets]);
  const availableCategories = useMemo(
    () => EXPENSE_CATEGORIES.filter((category) => !usedCategories.has(category)),
    [usedCategories],
  );

  useEffect(() => {
    setForm((prev) => {
      if (availableCategories.includes(prev.category)) return prev;
      return { ...prev, category: availableCategories[0] || '' };
    });
  }, [availableCategories]);

  const notifyChanged = async () => {
    await load();
    onChanged?.();
  };

  const handleCreate = async (event) => {
    event.preventDefault();
    setFormError('');
    if (!form.category) {
      setFormError('Every expense category already has a budget for this currency.');
      return;
    }
    setSaving(true);
    try {
      await api.post('/budgets', {
        category: form.category,
        monthlyLimit: Number(form.monthlyLimit),
        currency,
      });
      setForm({ category: '', monthlyLimit: '' });
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not create budget'));
    } finally {
      setSaving(false);
    }
  };

  const handleUpdate = async (budget) => {
    setBusyId(budget.id);
    setFormError('');
    try {
      await api.put(`/budgets/${budget.id}`, {
        category: budget.category,
        monthlyLimit: Number(editLimit),
        currency: budget.currency,
      });
      setEditingId('');
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not update budget'));
    } finally {
      setBusyId('');
    }
  };

  const handleDelete = async (budgetId) => {
    setBusyId(budgetId);
    setFormError('');
    try {
      await api.delete(`/budgets/${budgetId}`);
      if (editingId === budgetId) setEditingId('');
      await notifyChanged();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not delete budget'));
    } finally {
      setBusyId('');
    }
  };

  return (
    <article className="card finance-panel">
      <div className="card-head">
        <div>
          <h2>Budgets</h2>
          <p className="muted small">
            Monthly limits in {currency} for {month}.
          </p>
        </div>
        <button type="button" className="btn btn-ghost btn-sm" onClick={load} disabled={loading}>
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="panel-loader">Loading budgets…</div>
      ) : budgets.length === 0 ? (
        <div className="empty compact">No budgets yet. Add your first category limit below.</div>
      ) : (
        <div className="budget-list">
          {budgets.map((budget) => {
            const tone = budget.overBudget
              ? 'danger'
              : Number(budget.percentUsed) >= 80
                ? 'warning'
                : 'success';
            return (
              <div className={`budget-card ${budget.overBudget ? 'budget-over' : ''}`} key={budget.id}>
                <div className="budget-head">
                  <div>
                    <h3>{categoryLabel(budget.category)}</h3>
                    <span className="muted small">
                      {formatMoney(budget.spent, budget.currency)} of{' '}
                      {formatMoney(budget.monthlyLimit, budget.currency)}
                    </span>
                  </div>
                  <div className="badge-row">
                    {budget.overBudget && <span className="badge badge-danger">Over budget</span>}
                    <span className="badge badge-muted">{formatPercent(budget.percentUsed)}</span>
                  </div>
                </div>

                <ProgressBar value={budget.percentUsed} tone={tone} />

                <div className="budget-meta">
                  <span className="muted">
                    {budget.overBudget
                      ? `${formatMoney(Math.abs(Number(budget.remaining)), budget.currency)} over limit`
                      : `${formatMoney(budget.remaining, budget.currency)} remaining`}
                  </span>
                </div>

                {editingId === budget.id ? (
                  <div className="inline-edit">
                    <input
                      type="number"
                      min="0.01"
                      step="0.01"
                      aria-label="Monthly limit"
                      value={editLimit}
                      onChange={(event) => setEditLimit(event.target.value)}
                    />
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => handleUpdate(budget)}
                      disabled={busyId === budget.id || !editLimit}
                    >
                      {busyId === budget.id ? 'Saving…' : 'Save'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => setEditingId('')}
                      disabled={busyId === budget.id}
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
                        setEditingId(budget.id);
                        setEditLimit(String(budget.monthlyLimit));
                      }}
                    >
                      Edit limit
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => handleDelete(budget.id)}
                      disabled={busyId === budget.id}
                    >
                      {busyId === budget.id ? 'Deleting…' : 'Delete'}
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      <form className="inline-create" onSubmit={handleCreate}>
        <h3>Add budget</h3>
        {formError && <div className="alert alert-error">{formError}</div>}
        <div className="form-row">
          <label className="field">
            Category
            <select
              value={form.category}
              onChange={(event) => setForm({ ...form, category: event.target.value })}
              disabled={saving || availableCategories.length === 0}
            >
              {availableCategories.length === 0 && <option value="">All categories budgeted</option>}
              {availableCategories.map((category) => (
                <option key={category} value={category}>
                  {categoryLabel(category)}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            Monthly limit ({currency})
            <input
              type="number"
              required
              min="0.01"
              step="0.01"
              placeholder="500.00"
              value={form.monthlyLimit}
              onChange={(event) => setForm({ ...form, monthlyLimit: event.target.value })}
              disabled={saving || availableCategories.length === 0}
            />
          </label>
        </div>
        <button
          type="submit"
          className="btn btn-primary btn-sm"
          disabled={saving || availableCategories.length === 0 || !form.monthlyLimit}
        >
          {saving ? 'Saving…' : 'Add budget'}
        </button>
      </form>
    </article>
  );
}
