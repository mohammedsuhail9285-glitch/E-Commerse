import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Eye,
  FileText,
  Loader2,
  PauseCircle,
  Percent,
  ShieldAlert,
  ShieldCheck,
  Store,
  X,
  XCircle,
} from 'lucide-react';
import {
  activateAdminSeller,
  approveAdminSeller,
  deactivateAdminSeller,
  extractApiError,
  fetchAdminSellerDetails,
  fetchAdminSellerKycBlob,
  formatAdminDate,
  rejectAdminSeller,
  suspendAdminSeller,
  updateAdminSellerCommission,
  validateCommissionRateInput,
  verifyAdminSellerKyc,
} from '../services/adminService';
import { formatBusinessTypeLabel } from '../services/sellerService';
import AdminNav from '../components/admin/AdminNav';
import { KycStatusBadge, SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';
import Loading from '../components/common/Loading';

export function AdminSellerDetailsView({
  seller,
  loading = false,
  acting = false,
  viewingDocId = null,
  error = '',
  success = '',
  commissionInput = '0.00',
  reasonInput = '',
  kycNotes = {},
  onCommissionInputChange,
  onReasonInputChange,
  onKycNotesChange,
  onSaveCommission,
  onVerifyKyc,
  onViewKyc,
  onApprove,
  onRequestReject,
  onRequestSuspend,
  onDeactivate,
  onActivate,
}) {
  if (loading && !seller) {
    return (
      <div className="space-y-6">
        <AdminNav />
        <Loading label="Loading seller details..." />
      </div>
    );
  }

  const docs = Array.isArray(seller?.kycDocuments) ? seller.kycDocuments : [];
  const isHouse = Boolean(seller?.houseSeller);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <Link
            to="/admin/sellers"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Sellers
          </Link>
          <div className="mt-2 flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              {seller?.shopName || 'Seller Details'}
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
            {isHouse && (
              <span className="inline-flex items-center gap-1 rounded-full bg-brand-50 px-2.5 py-0.5 text-xs font-semibold text-brand-700 ring-1 ring-inset ring-brand-600/20">
                <Store className="h-3.5 w-3.5" />
                Protected House Seller
              </span>
            )}
          </div>
          {seller && (
            <p className="mt-1 text-xs text-slate-500">
              Slug: <span className="font-mono">{seller.slug}</span> · Registered {formatAdminDate(seller.createdAt)}
            </p>
          )}
        </div>
      </div>

      <AdminNav />

      {error && <AlertBanner variant="error" message={error} />}
      {success && <AlertBanner variant="success" message={success} />}

      {seller && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <div className="space-y-6 lg:col-span-2">
            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="text-base font-bold text-slate-900">Business & Compliance Profile</h2>
              <dl className="mt-4 grid grid-cols-1 gap-4 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs font-medium text-slate-500">Owner Name</dt>
                  <dd className="mt-0.5 font-semibold text-slate-900">{seller.ownerName || '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">Legal Business Name</dt>
                  <dd className="mt-0.5 font-semibold text-slate-900">{seller.businessName || '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">Business Type</dt>
                  <dd className="mt-0.5 text-slate-800">{formatBusinessTypeLabel(seller.businessType)}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">Account Email</dt>
                  <dd className="mt-0.5 text-slate-800">{seller.accountEmail || 'Platform managed'}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">Support Contact</dt>
                  <dd className="mt-0.5 text-slate-800">
                    {seller.supportEmail || '—'} · {seller.supportPhone || '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">Service Cities</dt>
                  <dd className="mt-0.5 text-slate-800">{seller.serviceCities || '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">PAN (Masked)</dt>
                  <dd className="mt-0.5 font-mono text-xs font-semibold text-slate-900">{seller.panMasked || '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">GSTIN</dt>
                  <dd className="mt-0.5 font-mono text-xs font-semibold text-slate-900">
                    {seller.gstin || 'Unregistered / Conditional exempt'}
                  </dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-xs font-medium text-slate-500">Registered Address</dt>
                  <dd className="mt-0.5 text-slate-800">
                    {[seller.addressLine1, seller.addressLine2, seller.city, seller.state, seller.postalCode]
                      .filter(Boolean)
                      .join(', ') || '—'}
                  </dd>
                </div>
              </dl>
            </section>

            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-base font-bold text-slate-900">Private KYC Documents</h2>
                <span className="text-xs text-slate-500">
                  {seller.gstRequired ? 'PAN + Bank + Business + GST required' : 'PAN + Bank + Business required'}
                </span>
              </div>

              {docs.length === 0 ? (
                <p className="mt-4 rounded-xl border border-dashed border-slate-300 bg-slate-50 px-4 py-5 text-sm text-slate-500">
                  {isHouse
                    ? 'System-owned house store does not require external KYC documents.'
                    : 'This seller has not uploaded any KYC documents yet.'}
                </p>
              ) : (
                <div className="mt-4 space-y-4">
                  {docs.map((doc) => (
                    <div
                      key={doc.id}
                      className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-sm"
                    >
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <div className="flex items-center gap-2">
                            <FileText className="h-4 w-4 text-brand-600" />
                            <span className="font-bold text-slate-900">{doc.documentType}</span>
                            <KycStatusBadge status={doc.verificationStatus} />
                          </div>
                          <p className="mt-1 text-xs text-slate-600">
                            File: {doc.originalFilename} ({doc.contentType})
                            {doc.documentReference ? ` · Ref: ${doc.documentReference}` : ''}
                          </p>
                        </div>

                        <button
                          type="button"
                          onClick={() => onViewKyc(doc)}
                          disabled={viewingDocId === doc.id}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-60"
                        >
                          {viewingDocId === doc.id ? (
                            <Loader2 className="h-3.5 w-3.5 animate-spin" />
                          ) : (
                            <Eye className="h-3.5 w-3.5" />
                          )}
                          <span>Inspect File</span>
                        </button>
                      </div>

                      <div className="mt-3 flex flex-col gap-2 sm:flex-row sm:items-center">
                        <input
                          type="text"
                          value={kycNotes[doc.id] ?? doc.reviewNotes ?? ''}
                          onChange={(event) => onKycNotesChange(doc.id, event.target.value)}
                          placeholder="Verification / rejection notes..."
                          aria-label={`Review notes for ${doc.documentType}`}
                          className="flex-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-brand-600 focus:outline-none"
                        />
                        <div className="flex items-center gap-2">
                          <button
                            type="button"
                            disabled={acting}
                            onClick={() => onVerifyKyc(doc.id, 'VERIFIED')}
                            className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            Verify
                          </button>
                          <button
                            type="button"
                            disabled={acting}
                            onClick={() => onVerifyKyc(doc.id, 'REJECTED')}
                            className="inline-flex items-center gap-1 rounded-lg bg-rose-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-rose-700 disabled:opacity-60"
                          >
                            <XCircle className="h-3.5 w-3.5" />
                            Reject Doc
                          </button>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          </div>

          <aside className="space-y-6">
            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex items-center gap-2">
                <Percent className="h-4 w-4 text-brand-600" />
                <h2 className="text-base font-bold text-slate-900">Commission Foundation</h2>
              </div>
              <p className="mt-1 text-xs text-slate-500">
                Default commission is 0.00%. Applies to future multi-vendor settlement phases.
              </p>
              {isHouse ? (
                <div className="mt-3 rounded-xl border border-brand-200 bg-brand-50 px-3 py-2.5 text-xs text-brand-900">
                  <p className="font-semibold">Fixed Rate: 0.00%</p>
                  <p className="mt-0.5">
                    Platform house store commission is locked at 0.00% and cannot be modified.
                  </p>
                </div>
              ) : (
                <div className="mt-3 flex items-center gap-2">
                  <input
                    id="admin-seller-commission"
                    type="number"
                    min="0"
                    max="50"
                    step="0.25"
                    value={commissionInput}
                    onChange={(event) => onCommissionInputChange(event.target.value)}
                    className="w-28 rounded-lg border border-slate-300 px-3 py-2 text-sm font-semibold text-slate-900 focus:border-brand-600 focus:outline-none"
                  />
                  <span className="text-sm font-medium text-slate-600">%</span>
                  <button
                    type="button"
                    disabled={acting}
                    onClick={onSaveCommission}
                    className="ml-auto rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-60"
                  >
                    Update Rate
                  </button>
                </div>
              )}
            </section>

            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 text-brand-600" />
                <h2 className="text-base font-bold text-slate-900">Moderation & Lifecycle</h2>
              </div>

              {isHouse ? (
                <p className="mt-3 rounded-xl border border-brand-200 bg-brand-50 p-3 text-xs text-brand-900">
                  ShopSphere Direct is the protected default house seller and stays permanently approved and active.
                </p>
              ) : (
                <div className="mt-4 space-y-3">
                  {seller.rejectionReason && (
                    <div className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">
                      Last Rejection Reason: {seller.rejectionReason}
                    </div>
                  )}
                  {seller.suspensionReason && (
                    <div className="rounded-lg border border-slate-300 bg-slate-100 px-3 py-2 text-xs text-slate-800">
                      Suspension Reason: {seller.suspensionReason}
                    </div>
                  )}

                  {(seller.approvalStatus === 'PENDING_APPROVAL' ||
                    seller.approvalStatus === 'REJECTED') && (
                    <button
                      type="button"
                      disabled={acting}
                      onClick={onApprove}
                      className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
                    >
                      <CheckCircle2 className="h-4 w-4" />
                      Approve Seller Store
                    </button>
                  )}

                  {seller.approvalStatus === 'APPROVED' && seller.active && (
                    <button
                      type="button"
                      disabled={acting}
                      onClick={onDeactivate}
                      className="inline-flex w-full items-center justify-center gap-2 rounded-lg border border-amber-300 bg-amber-50 px-4 py-2 text-sm font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-60"
                    >
                      <PauseCircle className="h-4 w-4" />
                      Deactivate Storefront
                    </button>
                  )}

                  {(seller.approvalStatus === 'SUSPENDED' ||
                    (seller.approvalStatus === 'APPROVED' && !seller.active)) && (
                    <button
                      type="button"
                      disabled={acting}
                      onClick={onActivate}
                      className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
                    >
                      <CheckCircle2 className="h-4 w-4" />
                      Activate Storefront
                    </button>
                  )}

                  <div className="border-t border-slate-100 pt-3">
                    <label htmlFor="admin-moderation-reason" className="block text-xs font-medium text-slate-700">
                      Rejection / Suspension Reason (min 5 chars)
                    </label>
                    <textarea
                      id="admin-moderation-reason"
                      rows={3}
                      value={reasonInput}
                      onChange={(event) => onReasonInputChange(event.target.value)}
                      placeholder="Explain clearly what needs correction or why the store is suspended..."
                      className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-brand-600 focus:outline-none"
                    />
                  </div>

                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-1">
                    {seller.approvalStatus !== 'SUSPENDED' && (
                      <button
                        type="button"
                        disabled={acting}
                        onClick={onRequestReject}
                        className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-rose-300 bg-white px-3.5 py-2 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-60"
                      >
                        <XCircle className="h-4 w-4" />
                        Reject Application
                      </button>
                    )}

                    {seller.approvalStatus !== 'SUSPENDED' && (
                      <button
                        type="button"
                        disabled={acting}
                        onClick={onRequestSuspend}
                        className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-rose-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-rose-700 disabled:opacity-60"
                      >
                        <ShieldAlert className="h-4 w-4" />
                        Suspend & Revoke Sessions
                      </button>
                    )}
                  </div>
                </div>
              )}
            </section>
          </aside>
        </div>
      )}
    </div>
  );
}

export function AdminSellerDetails() {
  const { id } = useParams();
  const [seller, setSeller] = useState(null);
  const [loading, setLoading] = useState(true);
  const [acting, setActing] = useState(false);
  const [viewingDocId, setViewingDocId] = useState(null);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [commissionInput, setCommissionInput] = useState('0.00');
  const [reasonInput, setReasonInput] = useState('');
  const [kycNotes, setKycNotes] = useState({});
  const [confirmAction, setConfirmAction] = useState(null);
  const [previewDoc, setPreviewDoc] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchAdminSellerDetails(id);
      setSeller(data);
      setCommissionInput(Number(data.commissionRate ?? 0).toFixed(2));
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load seller details.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    return () => {
      if (previewDoc?.blobUrl) {
        URL.revokeObjectURL(previewDoc.blobUrl);
      }
    };
  }, [previewDoc]);

  const runAction = async (fn, successMsg) => {
    setActing(true);
    setError('');
    setSuccess('');
    try {
      await fn();
      await load();
      setSuccess(successMsg);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to complete action.');
      setError(parsed.message);
    } finally {
      setActing(false);
    }
  };

  const handleVerifyKyc = (docId, status) => {
    const notes = kycNotes[docId] || '';
    if (status === 'REJECTED' && !notes.trim()) {
      setError('Please enter rejection notes before rejecting a KYC document.');
      return;
    }
    runAction(
      () => verifyAdminSellerKyc(id, docId, { status, reviewNotes: notes }),
      `KYC document marked as ${status}.`
    );
  };

  const handleViewKyc = async (doc) => {
    setViewingDocId(doc.id);
    setError('');
    try {
      const blob = await fetchAdminSellerKycBlob(id, doc.id);
      const blobUrl = URL.createObjectURL(blob);
      setPreviewDoc((prev) => {
        if (prev?.blobUrl) {
          URL.revokeObjectURL(prev.blobUrl);
        }
        return {
          title: `${doc.documentType} - ${doc.originalFilename}`,
          contentType: doc.contentType,
          blobUrl,
        };
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to open private KYC document.');
      setError(parsed.message);
    } finally {
      setViewingDocId(null);
    }
  };

  const handleRequestReasonAction = (type) => {
    if (!reasonInput.trim() || reasonInput.trim().length < 5) {
      setError('Please enter a reason of at least 5 characters first.');
      return;
    }
    setError('');
    setConfirmAction(type);
  };

  const handleConfirmAction = async () => {
    if (!confirmAction) return;
    if (confirmAction === 'REJECT') {
      setConfirmAction(null);
      await runAction(
        () => rejectAdminSeller(id, reasonInput),
        'Seller application rejected.'
      );
      return;
    }
    if (confirmAction === 'SUSPEND') {
      setConfirmAction(null);
      await runAction(
        () => suspendAdminSeller(id, reasonInput),
        'Seller suspended and existing active sessions revoked.'
      );
    }
  };

  return (
    <>
      <AdminSellerDetailsView
        seller={seller}
        loading={loading}
        acting={acting}
        viewingDocId={viewingDocId}
        error={error}
        success={success}
        commissionInput={commissionInput}
        reasonInput={reasonInput}
        kycNotes={kycNotes}
        onCommissionInputChange={setCommissionInput}
        onReasonInputChange={setReasonInput}
        onKycNotesChange={(docId, val) => setKycNotes((prev) => ({ ...prev, [docId]: val }))}
        onSaveCommission={() => {
          const commissionError = validateCommissionRateInput(commissionInput);
          if (commissionError) {
            setError(commissionError);
            return;
          }
          runAction(
            () => updateAdminSellerCommission(id, commissionInput),
            'Commission rate updated.'
          );
        }}
        onVerifyKyc={handleVerifyKyc}
        onViewKyc={handleViewKyc}
        onApprove={() => {
          const trimmedCommission = String(commissionInput ?? '').trim();
          if (trimmedCommission) {
            const commissionError = validateCommissionRateInput(trimmedCommission);
            if (commissionError) {
              setError(commissionError);
              return;
            }
          }
          runAction(
            () => approveAdminSeller(id, trimmedCommission ? commissionInput : null),
            'Seller approved and activated cleanly.'
          );
        }}
        onRequestReject={() => handleRequestReasonAction('REJECT')}
        onRequestSuspend={() => handleRequestReasonAction('SUSPEND')}
        onDeactivate={() =>
          runAction(() => deactivateAdminSeller(id), 'Seller storefront deactivated.')
        }
        onActivate={() =>
          runAction(() => activateAdminSeller(id), 'Seller storefront activated.')
        }
      />

      <ConfirmDialog
        open={Boolean(confirmAction)}
        title={
          confirmAction === 'SUSPEND'
            ? `Suspend ${seller?.shopName || 'Seller'}`
            : `Reject ${seller?.shopName || 'Seller'}`
        }
        message={
          confirmAction === 'SUSPEND'
            ? `Suspend ${seller?.shopName || 'this store'}? This immediately revokes active seller tokens and disables account login until reactivated.`
            : `Reject application for ${seller?.shopName || 'this store'}? The seller will be notified to correct profile or KYC documents.`
        }
        confirmLabel={confirmAction === 'SUSPEND' ? 'Suspend & Revoke' : 'Reject Seller'}
        loading={acting}
        onConfirm={handleConfirmAction}
        onCancel={() => setConfirmAction(null)}
      />

      {previewDoc && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/70 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label={previewDoc.title}
        >
          <div className="flex max-h-[90vh] w-full max-w-3xl flex-col overflow-hidden rounded-2xl bg-white shadow-xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-5 py-3.5">
              <h3 className="truncate text-sm font-bold text-slate-900">{previewDoc.title}</h3>
              <button
                type="button"
                onClick={() => setPreviewDoc(null)}
                aria-label="Close document preview"
                className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="flex-1 overflow-auto bg-slate-100 p-4">
              {previewDoc.contentType === 'application/pdf' ? (
                <iframe
                  src={previewDoc.blobUrl}
                  title={previewDoc.title}
                  className="h-[70vh] w-full rounded-lg border border-slate-200 bg-white"
                />
              ) : (
                <img
                  src={previewDoc.blobUrl}
                  alt={previewDoc.title}
                  className="mx-auto max-h-[70vh] rounded-lg object-contain shadow-sm"
                />
              )}
            </div>
          </div>
        </div>
      )}
    </>
  );
}

export default AdminSellerDetails;
