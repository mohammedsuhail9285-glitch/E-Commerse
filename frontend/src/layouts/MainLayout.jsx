import { Link, Outlet } from 'react-router-dom';
import Navbar from '../components/navbar/Navbar';
import CartNotification from '../components/cart/CartNotification';
import { useAuth } from '../hooks/useAuth';

export function MainLayout() {
  const { isAuthenticated, isAdmin } = useAuth();

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 text-slate-900">
      <Navbar />
      <CartNotification />

      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-8 sm:px-6 lg:px-8">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white">
        <div className="mx-auto flex max-w-7xl flex-col items-start justify-between gap-4 px-4 py-6 text-xs text-slate-500 sm:flex-row sm:items-center sm:px-6 lg:px-8">
          <p>
            ShopSphere &mdash; Full-Stack E-Commerce Platform (All prices in INR ₹)
          </p>
          <div className="flex flex-wrap items-center gap-5">
            <Link to="/products" className="transition hover:text-slate-900">
              Catalogue
            </Link>
            <Link to="/cart" className="transition hover:text-slate-900">
              Cart
            </Link>
            <Link to="/orders/lookup" className="transition hover:text-slate-900">
              Find Order
            </Link>
            <Link to={isAuthenticated ? '/account' : '/login'} className="transition hover:text-slate-900">
              {isAuthenticated ? 'My Account' : 'Sign In'}
            </Link>
            {isAdmin && (
              <>
                <Link to="/admin/dashboard" className="transition hover:text-slate-900">
                  Admin Dashboard
                </Link>
                <Link to="/admin/orders" className="transition hover:text-slate-900">
                  Admin Orders
                </Link>
                <Link to="/admin/products" className="transition hover:text-slate-900">
                  Product Management
                </Link>
              </>
            )}
            <Link to="/system-status" className="transition hover:text-slate-900">
              System Health
            </Link>
          </div>
        </div>
      </footer>
    </div>
  );
}

export default MainLayout;
