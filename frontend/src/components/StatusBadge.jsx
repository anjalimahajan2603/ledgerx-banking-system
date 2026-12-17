export default function StatusBadge({ status }) {
  const tone = {
    COMPLETED: 'success',
    FLAGGED: 'danger',
    OPEN: 'warning',
    REVIEWED: 'info',
    DISMISSED: 'muted',
    HIGH: 'danger',
    MEDIUM: 'warning',
    LOW: 'info',
    ADMIN: 'info',
    CUSTOMER: 'muted',
    CHECKING: 'info',
    SAVINGS: 'success',
    SYSTEM: 'muted',
  }[status] || 'muted';

  return <span className={`badge badge-${tone}`}>{status}</span>;
}
