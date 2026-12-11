import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { deleteReview, getMyReviews, updateReview } from '../services/reviewService';

function MyReviews() {
  const [reviews, setReviews] = useState([]);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(null);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setError('');
    try {
      const result = await getMyReviews();
      setReviews(result.content || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Your reviews could not be loaded.');
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const save = async (event) => {
    event.preventDefault();
    setSaving(true);
    try {
      await updateReview(editing.id, {
        rating: Number(editing.rating),
        title: editing.title,
        body: editing.body,
      });
      setEditing(null);
      await load();
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Review changes could not be saved.');
    } finally {
      setSaving(false);
    }
  };

  const remove = async (id) => {
    if (!window.confirm('Remove this review?')) return;
    try {
      await deleteReview(id);
      await load();
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'The review could not be removed.');
    }
  };

  return (
    <main className="mx-auto max-w-4xl space-y-5 px-4 py-8 sm:px-6">
      <div><p className="text-sm font-semibold uppercase tracking-wider text-brand-700">Your account</p><h1 className="mt-1 text-2xl font-bold text-slate-900">My product reviews</h1></div>
      {error && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
      {reviews.length === 0 ? <div className="rounded-xl border border-slate-200 bg-white p-8 text-center text-slate-600">You haven’t submitted any reviews yet. <Link to="/products" className="font-semibold text-brand-700">Browse products</Link></div> : (
        <ul className="space-y-4">{reviews.map((review) => (
          <li key={review.id} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            {editing?.id === review.id ? (
              <form onSubmit={save} className="space-y-3">
                <select aria-label="Rating" value={editing.rating} onChange={(event) => setEditing({ ...editing, rating: event.target.value })} className="rounded-lg border border-slate-300 px-3 py-2">{[5, 4, 3, 2, 1].map((value) => <option key={value} value={value}>{value} stars</option>)}</select>
                <input required maxLength={120} aria-label="Review headline" value={editing.title} onChange={(event) => setEditing({ ...editing, title: event.target.value })} className="block w-full rounded-lg border border-slate-300 px-3 py-2" />
                <textarea required maxLength={2000} aria-label="Review text" rows={4} value={editing.body} onChange={(event) => setEditing({ ...editing, body: event.target.value })} className="block w-full rounded-lg border border-slate-300 px-3 py-2" />
                <div className="flex gap-2"><button disabled={saving} className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white">Save for moderation</button><button type="button" onClick={() => setEditing(null)} className="rounded-lg border px-4 py-2 text-sm">Cancel</button></div>
              </form>
            ) : (
              <>
                <div className="flex flex-wrap items-start justify-between gap-3"><div><Link to={`/products/${review.productId}`} className="text-sm font-semibold text-brand-700 hover:underline">{review.productName}</Link><h2 className="mt-1 font-bold text-slate-900">{review.title}</h2></div><span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-700">{review.status}</span></div>
                <p className="mt-2 text-sm text-slate-600">{review.rating}/5 · {review.body}</p>
                {review.moderationNote && <p className="mt-2 text-sm text-rose-700">Moderator note: {review.moderationNote}</p>}
                <div className="mt-4 flex gap-2"><button onClick={() => setEditing(review)} disabled={review.status === 'DELETED' || review.status === 'REMOVED'} className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium disabled:opacity-50">Edit</button><button onClick={() => remove(review.id)} disabled={review.status === 'DELETED' || review.status === 'REMOVED'} className="rounded-lg border border-rose-200 px-3 py-1.5 text-sm font-medium text-rose-700 disabled:opacity-50">Remove</button></div>
              </>
            )}
          </li>
        ))}</ul>
      )}
    </main>
  );
}

export default MyReviews;
