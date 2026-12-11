import api from './api';

const data = (request) => request.then((response) => response.data);

export const getNotifications = (page = 0, size = 20) =>
  data(api.get('/notifications', { params: { page, size } }));
export const getUnreadNotificationCount = () => data(api.get('/notifications/unread-count'));
export const markNotificationRead = (id) => data(api.patch(`/notifications/${id}/read`));
export const markAllNotificationsRead = () => data(api.patch('/notifications/read-all'));
