import { createElement } from 'react';
import { NavLink } from 'react-router-dom';
import { Banknote, ClipboardList, FileCheck2, LayoutDashboard, MessageSquare, Package, RotateCcw, Store } from 'lucide-react';

const SELLER_LINKS = [
  { to: '/seller/dashboard', label: 'Overview', icon: LayoutDashboard },
  { to: '/seller/products', label: 'Products', icon: Package },
  { to: '/seller/orders', label: 'Orders', icon: ClipboardList },
  { to: '/seller/earnings', label: 'Earnings', icon: Banknote },
  { to: '/seller/returns', label: 'Returns', icon: RotateCcw },
  { to: '/seller/reviews', label: 'Reviews', icon: MessageSquare },
  { to: '/seller/profile', label: 'Shop Profile', icon: Store },
  { to: '/seller/kyc', label: 'KYC Documents', icon: FileCheck2 },
];

export function SellerNav() {
  return (
    <nav
      aria-label="Seller portal navigation"
      className="flex flex-wrap items-center gap-2 rounded-xl border border-slate-200 bg-white p-1.5 shadow-sm"
    >
      {SELLER_LINKS.map(({ to, label, icon }) => (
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

export default SellerNav;
