import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getNotifications, markAllNotificationsRead, markNotificationRead } from '../services/notificationService';

function Notifications() {
  const [notifications, setNotifications] = useState([]);
  const [error, setError] = useState('');
  const load = useCallback(async () => {
    setError('');
    try {
      const result = await getNotifications();
      setNotifications(result.content || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Notifications could not be loaded.');
    }
  }, []);
  useEffect(() => { load(); }, [load]);
  const markRead = async (notification) => {
    try {
      const updated = await markNotificationRead(notification.id);
      setNotifications((items) => items.map((item) => item.id === updated.id ? updated : item));
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'This notification could not be marked as read.');
    }
  };
  const markAll = async () => {
    try {
      await markAllNotificationsRead();
      setNotifications((items) => items.map((item) => ({ ...item, unread: false, readAt: item.readAt || new Date().toISOString() })));
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Notifications could not be marked as read.');
    }
  };
  return <main className="mx-auto max-w-4xl space-y-5 px-4 py-8 sm:px-6"><div className="flex flex-wrap items-end justify-between gap-3"><div><p className="text-sm font-semibold uppercase tracking-wider text-brand-700">Updates</p><h1 className="mt-1 text-2xl font-bold text-slate-900">Notifications</h1></div><button onClick={markAll} className="rounded-lg border border-slate-300 px-3 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50">Mark all as read</button></div>
    {error && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
    {notifications.length === 0 ? <p className="rounded-xl border border-slate-200 bg-white p-8 text-center text-slate-500">You’re all caught up. New order, payment, fulfilment, return, refund and review updates will appear here.</p> : <ul className="space-y-2">{notifications.map((item) => <li key={item.id} className={`rounded-xl border bg-white p-4 shadow-sm ${item.unread ? 'border-brand-200 ring-1 ring-brand-100' : 'border-slate-200'}`}><div className="flex items-start gap-3"><span className={`mt-1.5 h-2.5 w-2.5 shrink-0 rounded-full ${item.unread ? 'bg-brand-600' : 'bg-slate-200'}`} aria-label={item.unread ? 'Unread' : 'Read'} /><div className="min-w-0 flex-1"><div className="flex flex-wrap justify-between gap-2"><h2 className="font-semibold text-slate-900">{item.title}</h2><span className="text-xs text-slate-500">{new Date(item.createdAt).toLocaleString()}</span></div><p className="mt-1 text-sm leading-6 text-slate-600">{item.message}</p><div className="mt-3 flex gap-3">{item.targetUrl && <Link to={item.targetUrl} onClick={() => item.unread && markRead(item)} className="text-sm font-semibold text-brand-700 hover:underline">View details</Link>}{item.unread && <button onClick={() => markRead(item)} className="text-sm font-medium text-slate-600 hover:text-slate-900">Mark read</button>}</div></div></div></li>)}</ul>}</main>;
}
export default Notifications;
