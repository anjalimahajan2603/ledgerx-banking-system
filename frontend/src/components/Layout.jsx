import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">VC</span>
          VaultCore
        </div>
        <nav className="nav">
          <NavLink to="/" end>
            Accounts
          </NavLink>
          <NavLink to="/transfer">Transfer</NavLink>
          <NavLink to="/transactions">Transactions</NavLink>
          <NavLink to="/personal-finance">Personal Finance</NavLink>
          <NavLink to="/journey">Her Journey</NavLink>
          {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
        </nav>
        <div className="topbar-user">
          <span className="muted">
            {user?.fullName} · {user?.role}
          </span>
          <button type="button" className="btn btn-ghost" onClick={handleLogout}>
            Logout
          </button>
        </div>
      </header>
      <main className="content">
        <Outlet />
      </main>
      <footer className="footer muted">
        VaultCore · transactional integrity, double-entry ledger and double-spend protection
      </footer>
    </div>
  );
}
