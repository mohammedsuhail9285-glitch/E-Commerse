import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Star } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  createReview,
  getEligibleReviewPurchases,
  getProductReviews,
} from '../../services/reviewService';

function ProductReviews({ productId, productName, averageRating = 0, reviewCount = 0 }) {
  const { isAuthenticated, isAdmin, isSeller } = useAuth();
  const [reviews, setReviews] = useState([]);
  const [eligiblePurchases, setEligiblePurchases] = useState([]);
  const [loading, setLoading] = useState(true);
  const [message, setMessage] = useState('');
  const [rating, setRating] = useState(5);
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [purchaseId, setPurchaseId] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadReviews = useCallback(async () => {
    setLoading(true);
    try {
      const result = await getProductReviews(productId);
      setReviews(result.content || []);
    } catch {
      setMessage('Reviews could not be loaded. Please try again later.');
    } finally {
      setLoading(false);
    }
  }, [productId]);

  useEffect(() => {
    loadReviews();
  }, [loadReviews]);

  useEffect(() => {
    if (!isAuthenticated || isAdmin || isSeller) return;
    getEligibleReviewPurchases()
      .then((purchases) => {
        const matching = purchases.filter((purchase) => purchase.productId === Number(productId));
        setEligiblePurchases(matching);
        setPurchaseId(matching[0] ? String(matching[0].orderItemId) : '');
      })
      .catch(() => setMessage('Your eligible purchases could not be loaded.'));
  }, [isAuthenticated, isAdmin, isSeller, productId]);

  const submitReview = async (event) => {
    event.preventDefault();
    if (!purchaseId) return;
    setSubmitting(true);
    setMessage('');
    try {
      await createReview({ orderItemId: Number(purchaseId), rating, title, body });
      setEligiblePurchases((items) => items.filter((item) => item.orderItemId !== Number(purchaseId)));
      setTitle('');
      setBody('');
      setMessage('Thanks! Your review was submitted for moderation.');
    } catch (error) {
      setMessage(error.response?.data?.message || 'Your review could not be submitted.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="space-y-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-7" aria-labelledby="reviews-title">
      <div className="flex flex-wrap items-end justify-between gap-3 border-b border-slate-100 pb-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">Customer feedback</p>
          <h2 id="reviews-title" className="mt-1 text-xl font-bold text-slate-900">Reviews for {productName}</h2>
        </div>
        <div className="flex items-center gap-2 text-sm text-slate-600" aria-label={`${Number(averageRating).toFixed(1)} out of 5 stars`}>
          <Star className="h-5 w-5 fill-amber-400 text-amber-400" />
          <strong className="text-slate-900">{Number(averageRating).toFixed(1)}</strong>
          <span>({reviewCount} approved)</span>
        </div>
      </div>

      {message && <p role="status" className="rounded-lg bg-brand-50 px-4 py-3 text-sm text-brand-800">{message}</p>}

      {eligiblePurchases.length > 0 && (
        <form onSubmit={submitReview} className="space-y-3 rounded-xl bg-slate-50 p-4">
          <h3 className="font-semibold text-slate-900">Share your experience</h3>
          <label className="block text-sm font-medium text-slate-700">
            Verified purchase
            <select value={purchaseId} onChange={(event) => setPurchaseId(event.target.value)} className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2">
              {eligiblePurchases.map((purchase) => (
                <option key={purchase.orderItemId} value={purchase.orderItemId}>
                  {purchase.productName} · delivered {new Date(purchase.deliveredAt).toLocaleDateString()}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Rating
            <select value={rating} onChange={(event) => setRating(Number(event.target.value))} className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2">
              {[5, 4, 3, 2, 1].map((value) => <option key={value} value={value}>{value} {value === 1 ? 'star' : 'stars'}</option>)}
            </select>
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Headline
            <input required maxLength={120} value={title} onChange={(event) => setTitle(event.target.value)} className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2" />
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Your review
            <textarea required maxLength={2000} rows={4} value={body} onChange={(event) => setBody(event.target.value)} className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2" />
          </label>
          <button disabled={submitting} className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-60">
            {submitting ? 'Submitting…' : 'Submit review'}
          </button>
        </form>
      )}
      {isAuthenticated && !isAdmin && !isSeller && eligiblePurchases.length === 0 && (
        <p className="text-sm text-slate-500">Only customers with a delivered purchase can review this product.</p>
      )}
      {!isAuthenticated && <p className="text-sm text-slate-500"><Link to="/login" className="font-semibold text-brand-700 hover:underline">Sign in</Link> to see if you can review this product.</p>}

      {loading ? <p className="text-sm text-slate-500">Loading reviews…</p> : reviews.length === 0 ? (
        <p className="rounded-lg bg-slate-50 px-4 py-6 text-center text-sm text-slate-500">No approved reviews yet. Be the first to share feedback after a delivered purchase.</p>
      ) : (
        <ul className="divide-y divide-slate-100">
          {reviews.map((review) => (
            <li key={review.id} className="py-4 first:pt-0 last:pb-0">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="font-semibold text-slate-900">{review.title}</h3>
                <span className="inline-flex items-center gap-1 text-sm font-medium text-amber-600">
                  <Star className="h-4 w-4 fill-current" /> {review.rating}/5
                </span>
              </div>
              <p className="mt-1 text-sm leading-6 text-slate-600">{review.body}</p>
              <p className="mt-2 text-xs text-slate-500">{review.reviewerName} · Verified purchaser</p>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export default ProductReviews;
