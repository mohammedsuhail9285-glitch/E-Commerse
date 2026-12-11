import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { LogOut, Menu, Search, Shield, ShoppingBag, ShoppingCart, Store, User, X } from 'lucide-react';
import { useCart } from '../../hooks/useCart';
import { useAuth } from '../../hooks/useAuth';
import NotificationBell from './NotificationBell';

export function Navbar() {
  const [searchTerm, setSearchTerm] = useState('');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);
  const navigate = useNavigate();
  const { totalItems } = useCart();
  const {
    user,
    loading: authLoading,
    isAuthenticated,
    isAdmin,
    isSeller = false,
    logout,
  } = useAuth();

  const handleHeaderSearch = (event) => {
    event.preventDefault();
    const query = searchTerm.trim();
    navigate(query ? `/products?search=${encodeURIComponent(query)}` : '/products');
    setMobileMenuOpen(false);
  };

  const handleLogout = async () => {
    setLoggingOut(true);
    try {
      await logout();
      setMobileMenuOpen(false);
      navigate('/login', {
        replace: true,
        state: { notice: 'You have been signed out successfully.' },
      });
    } finally {
      setLoggingOut(false);
    }
  };

  const navLinkClasses = ({ isActive }) =>
    `rounded-lg px-3 py-2 text-sm font-medium transition ${
      isActive
        ? 'bg-brand-50 text-brand-700'
        : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
    }`;

  return (
    <header className="sticky top-0 z-40 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-3.5 sm:px-6 lg:px-8">
        <div className="flex items-center gap-6 lg:gap-8">
          <Link to="/" className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand-600 text-white shadow-sm">
              <ShoppingBag className="h-5 w-5" />
            </div>
            <span className="text-lg font-bold tracking-tight text-slate-900">
              ShopSphere
            </span>
          </Link>

          <nav className="hidden items-center gap-1 md:flex" aria-label="Primary navigation">
            <NavLink to="/products" className={navLinkClasses}>
              Products
            </NavLink>
            <NavLink to="/orders/lookup" className={navLinkClasses}>
              Find Order
            </NavLink>
            {isAuthenticated && (
              <NavLink to="/notifications" onClick={() => setMobileMenuOpen(false)} className={navLinkClasses}>
                Notifications
              </NavLink>
            )}
            {isAdmin && (
              <>
                <NavLink to="/admin/dashboard" className={navLinkClasses}>
                  Dashboard
                </NavLink>
                <NavLink to="/admin/orders" className={navLinkClasses}>
                  Orders
                </NavLink>
                <NavLink to="/admin/products" className={navLinkClasses}>
                  Products Admin
                </NavLink>
                <NavLink to="/admin/sellers" className={navLinkClasses}>
                  Sellers
                </NavLink>
              </>
            )}
            {isSeller && (
              <NavLink to="/seller/dashboard" className={navLinkClasses}>
                Seller Portal
              </NavLink>
            )}
            {isAuthenticated && !isAdmin && !isSeller && <NavLink to="/returns" className={navLinkClasses}>Returns</NavLink>}
            {!isAdmin && !isSeller && (
              <NavLink to="/sell/register" className={navLinkClasses}>
                Sell
              </NavLink>
            )}
          </nav>
        </div>

        <form
          onSubmit={handleHeaderSearch}
          className="hidden max-w-sm flex-1 md:block"
          role="search"
        >
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
              placeholder="Search products, descriptions, brands, or SKUs..."
              aria-label="Global product search"
              className="w-full rounded-lg border border-slate-200 bg-slate-50 py-2 pl-9 pr-4 text-sm text-slate-900 placeholder:text-slate-400 transition focus:border-brand-600 focus:bg-white focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>
        </form>

        <div className="flex items-center gap-2">
          {!authLoading &&
            (isAuthenticated ? (
              <div className="hidden items-center gap-2 md:flex">
                <NotificationBell />
                <NavLink
                  to="/account"
                  className={({ isActive }) =>
                    `inline-flex items-center gap-1.5 rounded-lg border px-3 py-2 text-sm font-medium transition ${
                      isActive
                        ? 'border-brand-200 bg-brand-50 text-brand-700'
                        : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300 hover:bg-slate-50'
                    }`
                  }
                >
                  {isAdmin ? (
                    <Shield className="h-4 w-4 text-indigo-600" />
                  ) : isSeller ? (
                    <Store className="h-4 w-4 text-brand-600" />
                  ) : (
                    <User className="h-4 w-4" />
                  )}
                  <span className="max-w-[120px] truncate">{user.fullName}</span>
                </NavLink>
                <button
                  type="button"
                  onClick={handleLogout}
                  disabled={loggingOut}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
                >
                  <LogOut className="h-4 w-4" />
                  <span>{loggingOut ? 'Signing Out...' : 'Sign Out'}</span>
                </button>
              </div>
            ) : (
              <div className="hidden items-center gap-1.5 md:flex">
                <NavLink to="/login" className={navLinkClasses}>
                  Sign In
                </NavLink>
                <Link
                  to="/register"
                  className="rounded-lg bg-brand-600 px-3 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700"
                >
                  Register
                </Link>
              </div>
            ))}

          <NavLink
            to="/cart"
            aria-label={`Shopping cart with ${totalItems} ${totalItems === 1 ? 'item' : 'items'}`}
            className={({ isActive }) =>
              `relative inline-flex items-center gap-1.5 rounded-lg border px-3 py-2 text-sm font-medium transition ${
                isActive
                  ? 'border-brand-200 bg-brand-50 text-brand-700'
                  : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300 hover:bg-slate-50'
              }`
            }
          >
            <ShoppingCart className="h-4 w-4" />
            <span className="hidden sm:inline">Cart</span>
            <span
              data-testid="navbar-cart-count"
              className={`rounded-full px-1.5 py-0.5 text-[11px] font-semibold leading-none ${
                totalItems > 0
                  ? 'bg-brand-600 text-white'
                  : 'bg-slate-100 text-slate-600'
              }`}
            >
              {totalItems}
            </span>
          </NavLink>

          <button
            type="button"
            onClick={() => setMobileMenuOpen((prev) => !prev)}
            aria-label={mobileMenuOpen ? 'Close navigation menu' : 'Open navigation menu'}
            aria-expanded={mobileMenuOpen}
            className="inline-flex items-center justify-center rounded-lg border border-slate-200 p-2 text-slate-600 transition hover:bg-slate-100 md:hidden"
          >
            {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {mobileMenuOpen && (
        <div className="border-t border-slate-200 bg-white px-4 py-4 md:hidden">
          <form onSubmit={handleHeaderSearch} className="mb-3" role="search">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                value={searchTerm}
                onChange={(event) => setSearchTerm(event.target.value)}
                placeholder="Search name, description, brand, SKU..."
                aria-label="Mobile product search"
                className="w-full rounded-lg border border-slate-200 bg-slate-50 py-2 pl-9 pr-4 text-sm text-slate-900 focus:border-brand-600 focus:bg-white focus:outline-none"
              />
            </div>
          </form>
          <nav className="flex flex-col gap-1" aria-label="Mobile navigation">
            <NavLink
              to="/products"
              onClick={() => setMobileMenuOpen(false)}
              className={navLinkClasses}
            >
              Products
            </NavLink>
            <NavLink
              to="/cart"
              onClick={() => setMobileMenuOpen(false)}
              className={navLinkClasses}
            >
              Shopping Cart ({totalItems})
            </NavLink>
            <NavLink
              to="/orders/lookup"
              onClick={() => setMobileMenuOpen(false)}
              className={navLinkClasses}
            >
              Find Order
            </NavLink>
            {isAdmin && (
              <>
                <NavLink
                  to="/admin/dashboard"
                  onClick={() => setMobileMenuOpen(false)}
                  className={navLinkClasses}
                >
                  Admin Dashboard
                </NavLink>
                <NavLink
                  to="/admin/orders"
                  onClick={() => setMobileMenuOpen(false)}
                  className={navLinkClasses}
                >
                  Manage Orders
                </NavLink>
                <NavLink
                  to="/admin/products"
                  onClick={() => setMobileMenuOpen(false)}
                  className={navLinkClasses}
                >
                  Manage Products
                </NavLink>
                <NavLink
                  to="/admin/sellers"
                  onClick={() => setMobileMenuOpen(false)}
                  className={navLinkClasses}
                >
                  Manage Sellers
                </NavLink>
                <NavLink to="/admin/reviews" onClick={() => setMobileMenuOpen(false)} className={navLinkClasses}>Review Moderation</NavLink>
              </>
            )}
            {isSeller && (
              <>
                <NavLink
                  to="/seller/dashboard"
                  onClick={() => setMobileMenuOpen(false)}
                  className={navLinkClasses}
                >
                  Seller Portal
                </NavLink>
                <NavLink to="/seller/reviews" onClick={() => setMobileMenuOpen(false)} className={navLinkClasses}>Product Reviews</NavLink>
              </>
            )}
            {isAuthenticated && !isAdmin && !isSeller && <NavLink to="/returns" onClick={() => setMobileMenuOpen(false)} className="block rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-100">Returns</NavLink>}
            {isAuthenticated && !isAdmin && !isSeller && <NavLink to="/reviews" onClick={() => setMobileMenuOpen(false)} className={navLinkClasses}>My Reviews</NavLink>}
            {!isAdmin && !isSeller && (
              <NavLink
                to="/sell/register"
                onClick={() => setMobileMenuOpen(false)}
                className={navLinkClasses}
              >
                Sell on ShopSphere
              </NavLink>
            )}
            <div className="my-1 border-t border-slate-100 pt-1">
              {isAuthenticated ? (
                <>
                  <NavLink
                    to="/account"
                    onClick={() => setMobileMenuOpen(false)}
                    className={navLinkClasses}
                  >
                    My Account ({user.fullName})
                  </NavLink>
                  <button
                    type="button"
                    onClick={handleLogout}
                    disabled={loggingOut}
                    className="w-full rounded-lg px-3 py-2 text-left text-sm font-medium text-rose-600 transition hover:bg-rose-50"
                  >
                    {loggingOut ? 'Signing Out...' : 'Sign Out'}
                  </button>
                </>
              ) : (
                <>
                  <NavLink
                    to="/login"
                    onClick={() => setMobileMenuOpen(false)}
                    className={navLinkClasses}
                  >
                    Sign In
                  </NavLink>
                  <NavLink
                    to="/register"
                    onClick={() => setMobileMenuOpen(false)}
                    className={navLinkClasses}
                  >
                    Create Account
                  </NavLink>
                </>
              )}
            </div>
          </nav>
        </div>
      )}
    </header>
  );
}

export default Navbar;
