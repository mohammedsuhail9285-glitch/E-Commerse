import { useCallback, useEffect, useState } from 'react';
import { approveReview, getAdminReviews, rejectReview } from '../services/reviewService';

function AdminReviews() {
  const [reviews, setReviews] = useState([]);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const load = useCallback(async () => {
    setError('');
    try {
      const result = await getAdminReviews({ page: 0, size: 50 });
      setReviews(result.content || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Reviews could not be loaded.');
    }
  }, []);
  useEffect(() => { load(); }, [load]);
  const moderate = async (review, approved) => {
    const note = approved ? null : window.prompt('Reason for rejecting this review:');
    if (!approved && !note?.trim()) return;
    setBusyId(review.id);
    try {
      if (approved) await approveReview(review.id);
      else await rejectReview(review.id, note.trim());
      await load();
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Review moderation failed.');
    } finally {
      setBusyId(null);
    }
  };
  return <main className="mx-auto max-w-5xl space-y-5 px-4 py-8 sm:px-6"><div><p className="text-sm font-semibold uppercase tracking-wider text-brand-700">Administration</p><h1 className="mt-1 text-2xl font-bold text-slate-900">Review moderation</h1><p className="mt-1 text-sm text-slate-500">Approve appropriate verified-purchase reviews or reject them with a reason.</p></div>
    {error && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
    {reviews.length === 0 ? <p className="rounded-xl border border-slate-200 bg-white p-8 text-center text-slate-500">No reviews awaiting moderation.</p> : <ul className="space-y-3">{reviews.map((review) => <li key={review.id} className="rounded-xl border border-slate-200 bg-white p-5"><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-semibold uppercase tracking-wide text-brand-700">{review.productName} · {review.status}</p><h2 className="mt-1 font-bold text-slate-900">{review.title}</h2></div><span className="text-sm font-semibold text-amber-600">{review.rating}/5</span></div><p className="mt-2 text-sm leading-6 text-slate-600">{review.body}</p><p className="mt-2 text-xs text-slate-500">{review.reviewerName}</p>{review.status === 'PENDING' && <div className="mt-4 flex gap-2"><button disabled={busyId === review.id} onClick={() => moderate(review, true)} className="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-60">Approve</button><button disabled={busyId === review.id} onClick={() => moderate(review, false)} className="rounded-lg border border-rose-200 px-3 py-2 text-sm font-semibold text-rose-700 disabled:opacity-60">Reject</button></div>}</li>)}</ul>}</main>;
}
export default AdminReviews;
