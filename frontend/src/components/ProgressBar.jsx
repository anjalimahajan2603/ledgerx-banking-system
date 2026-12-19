export default function ProgressBar({ value, tone = 'primary', label }) {
  const clamped = Math.max(0, Math.min(100, Number(value) || 0));

  return (
    <div className="progress-wrap">
      {label && <span className="progress-label">{label}</span>}
      <div
        className="progress"
        role="progressbar"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={Math.round(clamped)}
      >
        <div className={`progress-fill progress-${tone}`} style={{ width: `${clamped}%` }} />
      </div>
    </div>
  );
}
