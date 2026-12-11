import { useCallback, useEffect, useState } from 'react';
import { Bell } from 'lucide-react';
import { Link } from 'react-router-dom';
import { getUnreadNotificationCount } from '../../services/notificationService';

function NotificationBell() {
  const [unread, setUnread] = useState(null);
  const [error, setError] = useState('');
  const refresh = useCallback(async () => {
    try {
      const result = await getUnreadNotificationCount();
      setUnread(Number(result.unreadCount) || 0);
      setError('');
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Unread notification count is unavailable.');
    }
  }, []);

  useEffect(() => {
    refresh();
    const timer = window.setInterval(refresh, 60000);
    return () => window.clearInterval(timer);
  }, [refresh]);

  return (
    <Link
      to="/notifications"
      aria-label={`Notifications${unread ? `, ${unread} unread` : ''}${error ? `, ${error}` : ''}`}
      title={error || undefined}
      className="relative inline-flex h-10 w-10 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-700 transition hover:bg-slate-50"
    >
      <Bell className="h-4 w-4" />
      {error && <span className="absolute -right-1 -top-1 h-3 w-3 rounded-full bg-rose-600" aria-label="Notification count unavailable" />}
      {!error && unread > 0 && <span className="absolute -right-1 -top-1 min-w-5 rounded-full bg-rose-600 px-1 text-center text-[10px] font-bold leading-5 text-white">{unread > 99 ? '99+' : unread}</span>}
    </Link>
  );
}

export default NotificationBell;
