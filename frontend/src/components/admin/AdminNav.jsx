import { createElement } from 'react';
import { NavLink } from 'react-router-dom';
import { Banknote, ClipboardList, LayoutDashboard, MessageSquare, Package, RotateCcw, Store } from 'lucide-react';

const ADMIN_LINKS = [
  { to: '/admin/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/admin/orders', label: 'Orders', icon: ClipboardList },
  { to: '/admin/payouts', label: 'Payouts', icon: Banknote },
  { to: '/admin/returns', label: 'Returns', icon: RotateCcw },
  { to: '/admin/reviews', label: 'Reviews', icon: MessageSquare },
  { to: '/admin/products', label: 'Products', icon: Package },
  { to: '/admin/sellers', label: 'Sellers', icon: Store },
];

export function AdminNav() {
  return (
    <nav
      aria-label="Admin navigation"
      className="flex flex-wrap items-center gap-2 rounded-xl border border-slate-200 bg-white p-1.5 shadow-sm"
    >
      {ADMIN_LINKS.map(({ to, label, icon }) => (
        <NavLink
          key={to}
          to={to}
          className={({ isActive }) =>
            `inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-xs font-semibold transition sm:text-sm ${
              isActive
                ? 'bg-brand-600 text-white shadow-sm'
                : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
            }`
          }
        >
          {createElement(icon, { className: 'h-4 w-4' })}
          <span>{label}</span>
        </NavLink>
      ))}
    </nav>
  );
}

export default AdminNav;
