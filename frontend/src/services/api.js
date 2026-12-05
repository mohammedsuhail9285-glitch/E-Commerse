import axios from 'axios';

const API_BASE_URL = import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8080/api';
export const DEFAULT_API_TIMEOUT_MS = 10000;

/**
 * Resolves the Axios request timeout from VITE_API_TIMEOUT_MS with a safe 10000 ms fallback.
 */
export function resolveApiTimeoutMs(rawTimeout = import.meta.env?.VITE_API_TIMEOUT_MS) {
  if (rawTimeout === undefined || rawTimeout === null || String(rawTimeout).trim() === '') {
    return DEFAULT_API_TIMEOUT_MS;
  }
  const parsed = Number(String(rawTimeout).trim());
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return DEFAULT_API_TIMEOUT_MS;
  }
  return Math.floor(parsed);
}

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  withCredentials: true,
  timeout: resolveApiTimeoutMs(),
});

let unauthorizedHandler = null;

/**
 * Registers a callback invoked when an authenticated API call returns 401 Unauthorized.
 */
export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === 'function' ? handler : null;
}

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    const url = error?.config?.url || '';
    const isAuthProbeOrLogin =
      url.includes('/auth/me') || url.includes('/auth/login') || url.includes('/auth/register');

    if (status === 401 && !isAuthProbeOrLogin && unauthorizedHandler) {
      unauthorizedHandler();
    }
    return Promise.reject(error);
  }
);

export default api;
