import { Suspense, lazy } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { CartProvider } from './context/CartContext';
import MainLayout from './layouts/MainLayout';
import ProtectedRoute from './components/auth/ProtectedRoute';
import Loading from './components/common/Loading';
import Products from './pages/Products';

const ProductDetails = lazy(() => import('./pages/ProductDetails'));
const Cart = lazy(() => import('./pages/Cart'));
const Checkout = lazy(() => import('./pages/Checkout'));
const OrderConfirmation = lazy(() => import('./pages/OrderConfirmation'));
const AdminDashboard = lazy(() => import('./pages/AdminDashboard'));
const AdminOrders = lazy(() => import('./pages/AdminOrders'));
const AdminOrderDetails = lazy(() => import('./pages/AdminOrderDetails'));
const AdminProducts = lazy(() => import('./pages/AdminProducts'));
const AdminSellers = lazy(() => import('./pages/AdminSellers'));
const AdminSellerDetails = lazy(() => import('./pages/AdminSellerDetails'));
const AdminPayouts = lazy(() => import('./pages/AdminPayouts'));
const SellerRegister = lazy(() => import('./pages/SellerRegister'));
const SellerDashboard = lazy(() => import('./pages/SellerDashboard'));
const SellerProducts = lazy(() => import('./pages/SellerProducts'));
const SellerOrders = lazy(() => import('./pages/SellerOrders'));
const SellerOrderDetails = lazy(() => import('./pages/SellerOrderDetails'));
const SellerProfile = lazy(() => import('./pages/SellerProfile'));
const SellerKyc = lazy(() => import('./pages/SellerKyc'));
const SellerEarnings = lazy(() => import('./pages/SellerEarnings'));
const CustomerReturns = lazy(() => import('./pages/CustomerReturns'));
const MyReviews = lazy(() => import('./pages/MyReviews'));
const SellerReviews = lazy(() => import('./pages/SellerReviews'));
const AdminReviews = lazy(() => import('./pages/AdminReviews'));
const Notifications = lazy(() => import('./pages/Notifications'));
const SellerReturns = lazy(() => import('./pages/SellerReturns'));
const AdminReturns = lazy(() => import('./pages/AdminReturns'));
const SystemStatus = lazy(() => import('./pages/SystemStatus'));
const Login = lazy(() => import('./pages/Login'));
const Register = lazy(() => import('./pages/Register'));
const Account = lazy(() => import('./pages/Account'));
const NotFound = lazy(() => import('./pages/NotFound'));

function App() {
  return (
    <AuthProvider>
      <CartProvider>
        <BrowserRouter>
          <Suspense fallback={<Loading label="Loading page..." />}>
            <Routes>
              <Route element={<MainLayout />}>
                <Route path="/" element={<Navigate to="/products" replace />} />
                <Route path="/products" element={<Products />} />
                <Route path="/products/:id" element={<ProductDetails />} />
                <Route path="/cart" element={<Cart />} />
                <Route path="/checkout" element={<Checkout />} />
                <Route path="/order-confirmation/:orderNumber" element={<OrderConfirmation />} />
                <Route path="/orders/lookup" element={<OrderConfirmation />} />
                <Route path="/returns" element={<ProtectedRoute allowedRoles={['CUSTOMER']}><CustomerReturns /></ProtectedRoute>} />
                <Route path="/reviews" element={<ProtectedRoute allowedRoles={['CUSTOMER']}><MyReviews /></ProtectedRoute>} />
                <Route path="/notifications" element={<ProtectedRoute allowedRoles={['CUSTOMER', 'SELLER', 'ADMIN']}><Notifications /></ProtectedRoute>} />
                <Route path="/login" element={<Login />} />
                <Route path="/register" element={<Register />} />
                <Route
                  path="/account"
                  element={
                    <ProtectedRoute>
                      <Account />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <Navigate to="/admin/dashboard" replace />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/dashboard"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/orders"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminOrders />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/orders/:orderNumber"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminOrderDetails />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/products"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminProducts />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/sellers"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminSellers />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/sellers/:id"
                  element={
                    <ProtectedRoute allowedRoles={['ADMIN']}>
                      <AdminSellerDetails />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/payouts"
                  element={<ProtectedRoute allowedRoles={['ADMIN']}><AdminPayouts /></ProtectedRoute>}
                />
                <Route path="/admin/returns" element={<ProtectedRoute allowedRoles={['ADMIN']}><AdminReturns /></ProtectedRoute>} />
                <Route path="/admin/reviews" element={<ProtectedRoute allowedRoles={['ADMIN']}><AdminReviews /></ProtectedRoute>} />
                <Route path="/sell/register" element={<SellerRegister />} />
                <Route
                  path="/seller"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <Navigate to="/seller/dashboard" replace />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/dashboard"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/products"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerProducts />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/orders"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerOrders />
                    </ProtectedRoute>
                  }
                />
                <Route path="/seller/returns" element={<ProtectedRoute allowedRoles={['SELLER']}><SellerReturns /></ProtectedRoute>} />
                <Route path="/seller/reviews" element={<ProtectedRoute allowedRoles={['SELLER']}><SellerReviews /></ProtectedRoute>} />
                <Route
                  path="/seller/orders/:subOrderNumber"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerOrderDetails />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/profile"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerProfile />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/kyc"
                  element={
                    <ProtectedRoute allowedRoles={['SELLER']}>
                      <SellerKyc />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seller/earnings"
                  element={<ProtectedRoute allowedRoles={['SELLER']}><SellerEarnings /></ProtectedRoute>}
                />
                <Route path="/system-status" element={<SystemStatus />} />
                <Route path="*" element={<NotFound />} />
              </Route>
            </Routes>
          </Suspense>
        </BrowserRouter>
      </CartProvider>
    </AuthProvider>
  );
}

export default App;
