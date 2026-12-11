import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  ClipboardList,
  Clock,
  FileCheck2,
  MapPin,
  Package,
  Percent,
  RefreshCw,
  ShieldCheck,
  Store,
} from 'lucide-react';
import {
  extractApiError,
  fetchMySellerProfile,
  formatBusinessTypeLabel,
  KYC_DOCUMENT_TYPES,
} from '../services/sellerService';
import { fetchSellerDashboardStats } from '../services/sellerProductService';
import { fetchSellerOrderStats } from '../services/sellerOrderService';
import { formatINR } from '../utils/formatCurrency';
import SellerNav from '../components/seller/SellerNav';
import { KycStatusBadge, SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import AlertBanner from '../components/common/AlertBanner';
import Loading from '../components/common/Loading';

export function SellerDashboardView({
  seller,
  productStats = null,
  orderStats = null,
  loading = false,
  error = '',
  onRefresh,
}) {
  if (loading && !seller) {
    return (
      <div className="space-y-6">
        <SellerNav />
        <Loading label="Loading seller portal..." />
      </div>
    );
  }

  const docs = Array.isArray(seller?.kycDocuments) ? seller.kycDocuments : [];
  const verifiedDocs = docs.filter((doc) => doc.verificationStatus === 'VERIFIED').length;
  const requiredCount = seller?.gstRequired ? 4 : 3;
  const missingDocs = Array.isArray(seller?.missingRequiredDocuments)
    ? seller.missingRequiredDocuments
    : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              {seller?.shopName || 'Seller Dashboard'}
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Manage your business profile, verification documents, and storefront activation status.
          </p>
        </div>

        {onRefresh && (
          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="inline-flex items-center gap-2 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        )}
      </div>

      <SellerNav />

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            onRefresh && (
              <button
                type="button"
                onClick={onRefresh}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      {seller && (
        <>
          {seller.approvalStatus === 'PENDING_APPROVAL' && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
              <div className="flex items-start gap-3">
                <Clock className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
                <div>
                  <p className="font-semibold">Application Under Admin Review</p>
                  <p className="mt-1 text-xs text-amber-800">
                    {missingDocs.length > 0
                      ? `Upload all required KYC documents (${missingDocs.join(', ')}) so an administrator can verify and approve your store.`
                      : 'All required KYC documents have been submitted. Operational catalog and order features unlock once an administrator approves your store.'}
                  </p>
                </div>
              </div>
            </div>
          )}

          {seller.approvalStatus === 'REJECTED' && (
            <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-900">
              <div className="flex items-start gap-3">
                <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
                <div>
                  <p className="font-semibold">Seller Application Rejected</p>
                  <p className="mt-1 text-xs text-rose-800">
                    Reason: {seller.rejectionReason || 'Please review your KYC documents and business details.'}
                  </p>
                  <p className="mt-1 text-xs text-rose-700">
                    Updating your shop profile or re-uploading KYC documents will resubmit your store for review.
                  </p>
                </div>
              </div>
            </div>
          )}

          {seller.approvalStatus === 'SUSPENDED' && (
            <div className="rounded-xl border border-slate-300 bg-slate-100 p-4 text-sm text-slate-900">
              <div className="flex items-start gap-3">
                <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
                <div>
                  <p className="font-semibold">Storefront Suspended</p>
                  <p className="mt-1 text-xs text-slate-700">
                    Reason: {seller.suspensionReason || 'Suspended by administrator.'}
                  </p>
                </div>
              </div>
            </div>
          )}

          {seller.approvalStatus === 'APPROVED' && !seller.operational && (
            <AlertBanner
              variant="warning"
              message="Your store is approved but currently deactivated by an administrator. Operational features are paused."
            />
          )}

          {seller.operational && (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
              <div className="flex items-start gap-3">
                <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-emerald-600" />
                <div>
                  <p className="font-semibold">Store Verified & Active</p>
                  <p className="mt-1 text-xs text-emerald-800">
                    Your ShopSphere seller account is approved and active. Manage products, pricing, and stock in your seller catalogue.
                  </p>
                </div>
              </div>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between text-xs font-medium text-slate-500">
                <span>Store Status</span>
                <Store className="h-4 w-4 text-brand-600" />
              </div>
              <div className="mt-3 flex items-center gap-2">
                <SellerStatusBadge status={seller.approvalStatus} />
                <span className="text-xs font-medium text-slate-600">
                  {seller.active ? 'Active' : 'Inactive'}
                </span>
              </div>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between text-xs font-medium text-slate-500">
                <span>KYC Verification</span>
                <FileCheck2 className="h-4 w-4 text-emerald-600" />
              </div>
              <p className="mt-2 text-2xl font-bold text-slate-900">
                {verifiedDocs} / {requiredCount} Verified
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {seller.gstRequired ? 'PAN + Bank + Business + GST' : 'PAN + Bank + Business'}
              </p>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between text-xs font-medium text-slate-500">
                <span>Platform Commission</span>
                <Percent className="h-4 w-4 text-indigo-600" />
              </div>
              <p className="mt-2 text-2xl font-bold text-slate-900">
                {Number(seller.commissionRate ?? 0).toFixed(2)}%
              </p>
              <p className="mt-1 text-xs text-slate-500">Configured by marketplace admin</p>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between text-xs font-medium text-slate-500">
                <span>Service Regions</span>
                <MapPin className="h-4 w-4 text-amber-600" />
              </div>
              <p className="mt-2 truncate text-sm font-semibold text-slate-900">
                {seller.serviceCities || seller.city}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {seller.city}, {seller.state}
              </p>
            </div>
          </div>

          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-2">
                <Package className="h-5 w-5 text-brand-600" />
                <div>
                  <h2 className="text-base font-bold text-slate-900">Product Catalogue Overview</h2>
                  <p className="text-xs text-slate-500">
                    Live storefront visibility requires admin product approval and active inventory status.
                  </p>
                </div>
              </div>
              <Link
                to="/seller/products"
                className="inline-flex items-center gap-1.5 self-start rounded-lg bg-brand-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm transition hover:bg-brand-700 sm:self-auto"
              >
                <span>Manage Products</span>
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>

            <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
              <div className="rounded-xl border border-slate-100 bg-slate-50 p-3.5">
                <p className="text-xs font-medium text-slate-500">Total Listed</p>
                <p className="mt-1 text-xl font-bold text-slate-900">
                  {productStats?.totalProducts ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-emerald-100 bg-emerald-50/60 p-3.5">
                <p className="text-xs font-medium text-emerald-800">Live on Store</p>
                <p className="mt-1 text-xl font-bold text-emerald-900">
                  {productStats?.liveProducts ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-amber-100 bg-amber-50/70 p-3.5">
                <p className="text-xs font-medium text-amber-800">Pending Review</p>
                <p className="mt-1 text-xl font-bold text-amber-900">
                  {productStats?.pendingReviewProducts ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-rose-100 bg-rose-50/60 p-3.5">
                <p className="text-xs font-medium text-rose-800">Needs Attention</p>
                <p className="mt-1 text-xl font-bold text-rose-900">
                  {productStats?.rejectedProducts ?? 0}
                </p>
                <p className="text-[11px] text-rose-700">Rejected</p>
              </div>
              <div className="rounded-xl border border-slate-100 bg-slate-50 p-3.5">
                <p className="text-xs font-medium text-slate-500">Low / Out Stock</p>
                <p className="mt-1 text-xl font-bold text-slate-900">
                  {(productStats?.lowStockProducts ?? 0) + (productStats?.outOfStockProducts ?? 0)}
                </p>
                <p className="text-[11px] text-slate-500">
                  {productStats?.outOfStockProducts ?? 0} out of stock
                </p>
              </div>
            </div>
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-2">
                <ClipboardList className="h-5 w-5 text-brand-600" />
                <div>
                  <h2 className="text-base font-bold text-slate-900">Order Fulfilment Overview</h2>
                  <p className="text-xs text-slate-500">
                    Seller-specific shipments and collected sales after commission. View earnings and payout status separately.
                  </p>
                </div>
              </div>
              <Link
                to="/seller/orders"
                className="inline-flex items-center gap-1.5 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 sm:self-auto"
              >
                <span>Manage Orders</span>
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>

            <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
              <div className="rounded-xl border border-slate-100 bg-slate-50 p-3.5">
                <p className="text-xs font-medium text-slate-500">To Fulfill</p>
                <p className="mt-1 text-xl font-bold text-slate-900">
                  {orderStats?.actionableOrders ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-slate-100 bg-slate-50 p-3.5">
                <p className="text-xs font-medium text-slate-500">Shipped</p>
                <p className="mt-1 text-xl font-bold text-slate-900">
                  {orderStats?.shippedOrders ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-emerald-100 bg-emerald-50/60 p-3.5">
                <p className="text-xs font-medium text-emerald-800">Delivered</p>
                <p className="mt-1 text-xl font-bold text-emerald-900">
                  {orderStats?.deliveredOrders ?? 0}
                </p>
              </div>
              <div className="rounded-xl border border-slate-100 bg-slate-50 p-3.5">
                <p className="text-xs font-medium text-slate-500">Collected Sales After Commission</p>
                <p className="mt-1 text-xl font-bold text-slate-900">
                  {formatINR(orderStats?.paidNetEarnings ?? 0)}
                </p>
                <p className="mt-0.5 text-[11px] text-slate-500">Sales collected, less commission; this is not a seller payout.</p>
              </div>
            </div>
          </section>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-bold text-slate-900">Business & Store Summary</h2>
                <Link
                  to="/seller/profile"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 hover:text-brand-700"
                >
                  Edit Profile <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>
              <dl className="mt-4 space-y-2.5 text-sm">
                <div className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">Owner Name</dt>
                  <dd className="font-medium text-slate-900">{seller.ownerName || '—'}</dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">Business Name</dt>
                  <dd className="font-medium text-slate-900">{seller.businessName || '—'}</dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">Business Type</dt>
                  <dd className="font-medium text-slate-900">
                    {formatBusinessTypeLabel(seller.businessType)}
                  </dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">PAN (Masked)</dt>
                  <dd className="font-mono text-xs font-semibold text-slate-900">{seller.panMasked || '—'}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-slate-500">GSTIN</dt>
                  <dd className="font-mono text-xs font-semibold text-slate-900">
                    {seller.gstin || 'Not registered / Optional'}
                  </dd>
                </div>
              </dl>
            </section>

            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-bold text-slate-900">KYC Verification Checklist</h2>
                <Link
                  to="/seller/kyc"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 hover:text-brand-700"
                >
                  Manage KYC <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>
              <ul className="mt-4 space-y-2.5 text-sm">
                {KYC_DOCUMENT_TYPES.map((item) => {
                  const uploaded = docs.find((doc) => doc.documentType === item.type);
                  const required = item.alwaysRequired || seller.gstRequired;
                  return (
                    <li
                      key={item.type}
                      className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3.5 py-2.5"
                    >
                      <div>
                        <p className="font-medium text-slate-900">{item.label}</p>
                        <p className="text-xs text-slate-500">
                          {required ? 'Required for approval' : 'Optional unless GST registered'}
                        </p>
                      </div>
                      {uploaded ? (
                        <KycStatusBadge status={uploaded.verificationStatus} />
                      ) : (
                        <span className="inline-flex items-center gap-1 rounded-full bg-slate-200 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                          <ShieldCheck className="h-3 w-3" />
                          Not uploaded
                        </span>
                      )}
                    </li>
                  );
                })}
              </ul>
            </section>
          </div>
        </>
      )}
    </div>
  );
}

export function SellerDashboard() {
  const [seller, setSeller] = useState(null);
  const [productStats, setProductStats] = useState(null);
  const [orderStats, setOrderStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [profileData, statsData, orderStatsData] = await Promise.all([
        fetchMySellerProfile(),
        fetchSellerDashboardStats().catch(() => null),
        fetchSellerOrderStats().catch(() => null),
      ]);
      setSeller(profileData);
      setProductStats(statsData);
      setOrderStats(orderStatsData);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load your seller dashboard right now.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  return (
    <SellerDashboardView
      seller={seller}
      productStats={productStats}
      orderStats={orderStats}
      loading={loading}
      error={error}
      onRefresh={loadProfile}
    />
  );
}

export default SellerDashboard;
