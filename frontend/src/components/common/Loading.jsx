import { Loader2 } from 'lucide-react';

export function Loading({ label = 'Loading...', variant = 'spinner', count = 8 }) {
  if (variant === 'grid') {
    return (
      <div
        className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4"
        aria-busy="true"
        aria-label={label}
      >
        {Array.from({ length: count }).map((_, index) => (
          <div
            key={index}
            className="overflow-hidden rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
          >
            <div className="aspect-[4/3] w-full animate-pulse rounded-lg bg-slate-200" />
            <div className="mt-4 h-3 w-20 animate-pulse rounded bg-slate-200" />
            <div className="mt-2.5 h-4 w-3/4 animate-pulse rounded bg-slate-200" />
            <div className="mt-2 h-4 w-1/2 animate-pulse rounded bg-slate-200" />
            <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-3">
              <div className="h-5 w-20 animate-pulse rounded bg-slate-200" />
              <div className="h-8 w-24 animate-pulse rounded-lg bg-slate-200" />
            </div>
          </div>
        ))}
      </div>
    );
  }

  return (
    <div
      className="flex flex-col items-center justify-center rounded-xl border border-slate-200 bg-white px-6 py-16 text-center shadow-sm"
      role="status"
      aria-live="polite"
    >
      <Loader2 className="h-8 w-8 animate-spin text-brand-600" />
      <p className="mt-3 text-sm font-medium text-slate-600">{label}</p>
    </div>
  );
}

export default Loading;
