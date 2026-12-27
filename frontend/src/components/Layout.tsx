import React from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { LayoutDashboard, LogOut, PlusCircle, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export const Layout: React.FC = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="auth-brand-icon">
            <ShieldCheck size={20} />
          </div>
          <span>PayFlow</span>
        </div>

        <nav className="sidebar-nav">
          <NavLink to="/" end className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
            <LayoutDashboard size={18} />
            Dashboard
          </NavLink>
          <NavLink to="/payments/new" className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
            <PlusCircle size={18} />
            New Payment
          </NavLink>
        </nav>

        <div className="sim-badge">
          Demo environment — simulated payments only. No real money is transferred.
        </div>

        <div className="sidebar-user">
          <div className="user-info">
            <strong>{user?.username || 'Authenticated User'}</strong>
            <span>{user?.email || user?.role || 'Session active'}</span>
          </div>
          <button type="button" className="btn btn-danger btn-sm" onClick={handleLogout}>
            <LogOut size={15} />
            Sign out
          </button>
        </div>
      </aside>

      <main className="main-area">
        <Outlet />
      </main>
    </div>
  );
};
