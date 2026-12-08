import { ArrowLeft, ArrowRight, ImagePlus, RefreshCw, Star, Trash2 } from 'lucide-react';
import { MAX_GALLERY_IMAGES } from '../../utils/productImages';
import ProductImage from '../product/ProductImage';

/**
 * Gallery manager inside the Admin product modal supporting multi-image upload previews,
 * primary selection, reordering, replacement, and removal.
 */
export function ProductImageManager({
  items = [],
  error = '',
  disabled = false,
  onAddFiles,
  onReplaceFile,
  onSetPrimary,
  onMoveItem,
  onRemoveItem,
}) {
  const canUploadMore = items.length < MAX_GALLERY_IMAGES;

  return (
    <div className="space-y-3 rounded-xl border border-slate-200 bg-slate-50/70 p-4">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h3 className="text-sm font-semibold text-slate-800">
            Cloud Product Gallery ({items.length}/{MAX_GALLERY_IMAGES})
          </h3>
          <p className="text-xs text-slate-500">
            Upload JPEG, PNG, or WebP images (max 5 MB each). Preview, reorder, and pick the primary thumbnail before saving.
          </p>
        </div>

        <label
          htmlFor="prod-gallery-upload"
          className={`inline-flex cursor-pointer items-center justify-center gap-1.5 rounded-lg border px-3 py-2 text-xs font-semibold transition ${
            disabled || !canUploadMore
              ? 'cursor-not-allowed border-slate-200 bg-slate-100 text-slate-400'
              : 'border-brand-200 bg-white text-brand-700 shadow-sm hover:border-brand-300 hover:bg-brand-50'
          }`}
        >
          <ImagePlus className="h-4 w-4" />
          <span>Add Images</span>
          <input
            id="prod-gallery-upload"
            type="file"
            multiple
            accept="image/jpeg,image/png,image/webp"
            disabled={disabled || !canUploadMore}
            onChange={(event) => {
              const files = event.target.files ? Array.from(event.target.files) : [];
              event.target.value = '';
              if (files.length > 0 && onAddFiles) {
                onAddFiles(files);
              }
            }}
            className="sr-only"
          />
        </label>
      </div>

      {error && (
        <p role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-700">
          {error}
        </p>
      )}

      {items.length === 0 ? (
        <div className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-6 text-center text-xs text-slate-500">
          No gallery images selected yet. Add product photos above or specify a fallback Image URL below.
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {items.map((item, idx) => {
            const displaySrc = item.replacementPreviewUrl || item.previewUrl;
            const replaceInputId = `replace-img-${item.clientKey}`;
            const isReplacing = Boolean(item.replacementFile);
            const isStaged = item.kind === 'staged';

            return (
              <div
                key={item.clientKey}
                className={`flex flex-col overflow-hidden rounded-lg border bg-white shadow-sm ${
                  item.isPrimary ? 'border-brand-500 ring-1 ring-brand-500/30' : 'border-slate-200'
                }`}
              >
                <div className="relative aspect-[4/3] w-full overflow-hidden bg-slate-100">
                  <ProductImage
                    src={displaySrc}
                    alt={`Gallery image ${idx + 1}`}
                    iconSize="h-6 w-6"
                    className="h-full w-full object-cover"
                  />

                  <div className="absolute left-2 top-2 flex flex-wrap gap-1">
                    <span className="rounded bg-slate-900/75 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                      #{idx + 1}
                    </span>
                    {item.isPrimary && (
                      <span className="inline-flex items-center gap-0.5 rounded bg-brand-600 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                        <Star className="h-2.5 w-2.5 fill-current" />
                        Primary
                      </span>
                    )}
                    {isStaged && (
                      <span className="rounded bg-emerald-600 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                        New
                      </span>
                    )}
                    {isReplacing && (
                      <span className="rounded bg-amber-600 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                        Replacing
                      </span>
                    )}
                  </div>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-1.5 border-t border-slate-100 p-2">
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      disabled={disabled || idx === 0}
                      onClick={() => onMoveItem(idx, idx - 1)}
                      aria-label={`Move image ${idx + 1} left`}
                      title="Move earlier"
                      className="rounded border border-slate-200 p-1 text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                    >
                      <ArrowLeft className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      disabled={disabled || idx === items.length - 1}
                      onClick={() => onMoveItem(idx, idx + 1)}
                      aria-label={`Move image ${idx + 1} right`}
                      title="Move later"
                      className="rounded border border-slate-200 p-1 text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                    >
                      <ArrowRight className="h-3.5 w-3.5" />
                    </button>
                  </div>

                  <div className="flex flex-wrap items-center gap-1">
                    <button
                      type="button"
                      disabled={disabled || item.isPrimary}
                      onClick={() => onSetPrimary(item.clientKey)}
                      className={`rounded border px-2 py-1 text-[11px] font-semibold transition ${
                        item.isPrimary
                          ? 'border-brand-200 bg-brand-50 text-brand-700'
                          : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                      } disabled:cursor-default`}
                    >
                      {item.isPrimary ? 'Primary' : 'Set Primary'}
                    </button>

                    <label
                      htmlFor={replaceInputId}
                      title="Replace image"
                      className={`inline-flex cursor-pointer items-center gap-1 rounded border border-slate-200 bg-white px-2 py-1 text-[11px] font-medium text-slate-700 transition hover:bg-slate-50 ${
                        disabled ? 'cursor-not-allowed opacity-50' : ''
                      }`}
                    >
                      <RefreshCw className="h-3 w-3" />
                      <span>Replace</span>
                      <input
                        id={replaceInputId}
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        disabled={disabled}
                        onChange={(event) => {
                          const file = event.target.files?.[0];
                          event.target.value = '';
                          if (file && onReplaceFile) {
                            onReplaceFile(item.clientKey, file);
                          }
                        }}
                        className="sr-only"
                      />
                    </label>

                    <button
                      type="button"
                      disabled={disabled}
                      onClick={() => onRemoveItem(item.clientKey)}
                      aria-label={`Remove image ${idx + 1}`}
                      title="Remove image"
                      className="inline-flex items-center rounded border border-rose-200 bg-white p-1 text-rose-600 transition hover:bg-rose-50 disabled:opacity-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default ProductImageManager;
