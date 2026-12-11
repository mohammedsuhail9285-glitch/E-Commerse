import { useCallback, useEffect, useState } from 'react';
import { getSellerReviews } from '../services/reviewService';

function SellerReviews() {
  const [reviews, setReviews] = useState([]);
  const [error, setError] = useState('');
  const load = useCallback(async () => {
    try {
      const result = await getSellerReviews();
      setReviews(result.content || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Seller reviews could not be loaded.');
    }
  }, []);
  useEffect(() => { load(); }, [load]);
  return <main className="mx-auto max-w-5xl space-y-5 px-4 py-8 sm:px-6"><div><p className="text-sm font-semibold uppercase tracking-wider text-brand-700">Seller portal</p><h1 className="mt-1 text-2xl font-bold text-slate-900">Product reviews</h1></div>
    {error && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
    {reviews.length === 0 ? <p className="rounded-xl border border-slate-200 bg-white p-8 text-center text-slate-500">No reviews have been submitted for your products yet.</p> : <ul className="space-y-3">{reviews.map((review) => <li key={review.id} className="rounded-xl border border-slate-200 bg-white p-5"><div className="flex flex-wrap justify-between gap-2"><div><p className="text-xs font-semibold uppercase tracking-wide text-brand-700">{review.productName}</p><h2 className="mt-1 font-bold text-slate-900">{review.title}</h2></div><span className="text-sm font-semibold text-amber-600">{review.rating}/5 · {review.status}</span></div><p className="mt-2 text-sm leading-6 text-slate-600">{review.body}</p><p className="mt-2 text-xs text-slate-500">{review.reviewerName}</p></li>)}</ul>}</main>;
}
export default SellerReviews;
