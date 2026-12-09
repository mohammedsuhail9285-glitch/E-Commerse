import { useCallback, useEffect, useState } from 'react';
import { Eye, FileText, Loader2, Lock, Trash2, UploadCloud, X } from 'lucide-react';
import { useLocation } from 'react-router-dom';
import {
  deleteOwnedKycDocument,
  extractApiError,
  fetchMySellerProfile,
  fetchOwnedKycDocumentBlob,
  KYC_DOCUMENT_TYPES,
  uploadSellerKycDocument,
  validateKycFile,
} from '../services/sellerService';
import SellerNav from '../components/seller/SellerNav';
import { KycStatusBadge, SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';
import Loading from '../components/common/Loading';

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) {
    return '0 KB';
  }
  if (bytes >= 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  }
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

export function SellerKycView({
  seller,
  loading = false,
  uploadingType = '',
  viewingId = null,
  deletingId = null,
  notice = '',
  error = '',
  success = '',
  references = {},
  onReferenceChange,
  onUploadFile,
  onViewDocument,
  onRequestDelete,
}) {
  if (loading && !seller) {
    return (
      <div className="space-y-6">
        <SellerNav />
        <Loading label="Loading KYC documents..." />
      </div>
    );
  }

  const docs = Array.isArray(seller?.kycDocuments) ? seller.kycDocuments : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              KYC Document Verification
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Upload authentic JPEG, PNG, WebP, or PDF documents (max 5 MB each). Files are stored privately and never exposed on public URLs.
          </p>
        </div>
        <span className="inline-flex items-center gap-1.5 self-start rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-medium text-slate-700 sm:self-auto">
          <Lock className="h-3.5 w-3.5 text-brand-600" />
          Private Authenticated Storage
        </span>
      </div>

      <SellerNav />

      {notice && <AlertBanner variant="info" message={notice} />}
      {error && <AlertBanner variant="error" message={error} />}
      {success && <AlertBanner variant="success" message={success} />}

      {seller && (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
          {KYC_DOCUMENT_TYPES.map((spec) => {
            const doc = docs.find((item) => item.documentType === spec.type) || null;
            const isRequired = spec.alwaysRequired || Boolean(seller.gstRequired);
            const isUploading = uploadingType === spec.type;
            const cannotDelete =
              seller.approvalStatus === 'APPROVED' && doc?.verificationStatus === 'VERIFIED';
            const disabled = seller.approvalStatus === 'SUSPENDED' || Boolean(uploadingType);

            return (
              <section
                key={spec.type}
                className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
              >
                <div>
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <h2 className="text-base font-bold text-slate-900">{spec.label}</h2>
                      <p className="mt-0.5 text-xs text-slate-500">{spec.hint}</p>
                    </div>
                    <div className="flex items-center gap-2">
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                          isRequired
                            ? 'bg-indigo-50 text-indigo-700'
                            : 'bg-slate-100 text-slate-600'
                        }`}
                      >
                        {isRequired ? 'Required' : 'Conditional / Optional'}
                      </span>
                      {doc && <KycStatusBadge status={doc.verificationStatus} />}
                    </div>
                  </div>

                  {doc ? (
                    <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-xs">
                      <div className="flex items-center justify-between gap-2">
                        <span className="flex items-center gap-2 font-semibold text-slate-800">
                          <FileText className="h-4 w-4 text-brand-600" />
                          <span className="truncate max-w-[210px]">{doc.originalFilename}</span>
                        </span>
                        <span className="text-slate-500">{formatBytes(doc.byteSize)}</span>
                      </div>
                      {doc.documentReference && (
                        <p className="mt-1 text-slate-600">
                          Masked Ref: <span className="font-mono font-semibold">{doc.documentReference}</span>
                        </p>
                      )}
                      {doc.reviewNotes && (
                        <p className="mt-1.5 rounded-md bg-white px-2.5 py-1.5 text-slate-700 ring-1 ring-slate-200">
                          Admin Note: {doc.reviewNotes}
                        </p>
                      )}
                      <div className="mt-3 flex flex-wrap items-center gap-2">
                        <button
                          type="button"
                          onClick={() => onViewDocument(doc)}
                          disabled={viewingId === doc.id}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 disabled:opacity-60"
                        >
                          {viewingId === doc.id ? (
                            <Loader2 className="h-3.5 w-3.5 animate-spin" />
                          ) : (
                            <Eye className="h-3.5 w-3.5" />
                          )}
                          <span>View Document</span>
                        </button>

                        {!cannotDelete && (
                          <button
                            type="button"
                            onClick={() => onRequestDelete(doc)}
                            disabled={deletingId === doc.id || disabled}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-white px-3 py-1.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-50 disabled:opacity-60"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            <span>Remove</span>
                          </button>
                        )}
                      </div>
                    </div>
                  ) : (
                    <div className="mt-4 rounded-xl border border-dashed border-slate-300 bg-slate-50/70 px-4 py-4 text-xs text-slate-500">
                      No document uploaded for {spec.label} yet.
                    </div>
                  )}
                </div>

                <div className="mt-4 space-y-2 border-t border-slate-100 pt-4">
                  <input
                    type="text"
                    value={references[spec.type] || ''}
                    disabled={disabled}
                    onChange={(event) => onReferenceChange(spec.type, event.target.value)}
                    placeholder={spec.refPlaceholder}
                    aria-label={`${spec.label} reference`}
                    className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-xs text-slate-900 placeholder:text-slate-400 focus:border-brand-600 focus:outline-none disabled:bg-slate-100"
                  />
                  <label
                    htmlFor={`kyc-upload-${spec.type}`}
                    className={`inline-flex w-full cursor-pointer items-center justify-center gap-2 rounded-lg border px-4 py-2 text-xs font-semibold transition ${
                      disabled
                        ? 'cursor-not-allowed border-slate-200 bg-slate-100 text-slate-400'
                        : 'border-brand-200 bg-brand-50/70 text-brand-700 hover:bg-brand-100'
                    }`}
                  >
                    {isUploading ? (
                      <>
                        <Loader2 className="h-4 w-4 animate-spin" />
                        <span>Uploading securely...</span>
                      </>
                    ) : (
                      <>
                        <UploadCloud className="h-4 w-4" />
                        <span>{doc ? `Replace ${spec.label}` : `Upload ${spec.label}`}</span>
                      </>
                    )}
                    <input
                      id={`kyc-upload-${spec.type}`}
                      type="file"
                      accept="image/jpeg,image/png,image/webp,application/pdf"
                      disabled={disabled}
                      onChange={(event) => {
                        const file = event.target.files?.[0];
                        event.target.value = '';
                        if (file) {
                          onUploadFile(spec.type, file);
                        }
                      }}
                      className="sr-only"
                    />
                  </label>
                </div>
              </section>
            );
          })}
        </div>
      )}
    </div>
  );
}

export function SellerKyc() {
  const location = useLocation();
  const [seller, setSeller] = useState(null);
  const [loading, setLoading] = useState(true);
  const [uploadingType, setUploadingType] = useState('');
  const [viewingId, setViewingId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [references, setReferences] = useState({});
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [previewDoc, setPreviewDoc] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchMySellerProfile();
      setSeller(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load KYC documents right now.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, []);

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

  const handleUploadFile = async (documentType, file) => {
    const fileError = validateKycFile(file);
    if (fileError) {
      setError(fileError);
      setSuccess('');
      return;
    }

    setUploadingType(documentType);
    setError('');
    setSuccess('');
    try {
      await uploadSellerKycDocument({
        documentType,
        documentReference: references[documentType] || '',
        file,
      });
      await load();
      setSuccess('KYC document uploaded privately and queued for admin verification.');
    } catch (err) {
      const parsed = extractApiError(err, 'Failed to upload KYC document.');
      setError(parsed.message);
    } finally {
      setUploadingType('');
    }
  };

  const handleViewDocument = async (doc) => {
    setViewingId(doc.id);
    setError('');
    try {
      const blob = await fetchOwnedKycDocumentBlob(doc.id);
      const blobUrl = URL.createObjectURL(blob);
      setPreviewDoc((prev) => {
        if (prev?.blobUrl) {
          URL.revokeObjectURL(prev.blobUrl);
        }
        return {
          title: doc.originalFilename,
          contentType: doc.contentType,
          blobUrl,
        };
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to preview KYC document right now.');
      setError(parsed.message);
    } finally {
      setViewingId(null);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeletingId(deleteTarget.id);
    setError('');
    setSuccess('');
    try {
      await deleteOwnedKycDocument(deleteTarget.id);
      setDeleteTarget(null);
      await load();
      setSuccess('KYC document removed successfully.');
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to remove KYC document.');
      setError(parsed.message);
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <>
      <SellerKycView
        seller={seller}
        loading={loading}
        uploadingType={uploadingType}
        viewingId={viewingId}
        deletingId={deletingId}
        notice={location.state?.notice || ''}
        error={error}
        success={success}
        references={references}
        onReferenceChange={(type, val) => setReferences((prev) => ({ ...prev, [type]: val }))}
        onUploadFile={handleUploadFile}
        onViewDocument={handleViewDocument}
        onRequestDelete={(doc) => setDeleteTarget(doc)}
      />

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Remove KYC Document"
        message={`Remove ${deleteTarget?.originalFilename || 'this KYC document'}? You can upload a replacement document anytime before store approval.`}
        confirmLabel="Remove Document"
        loadingLabel="Removing..."
        loading={Boolean(deletingId)}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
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

export default SellerKyc;
