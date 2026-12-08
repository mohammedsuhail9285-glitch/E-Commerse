import axios from 'axios';

const API_BASE_URL = import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8080/api';
export const DEFAULT_API_TIMEOUT_MS = 10000;
const MUTATING_HTTP_METHODS = new Set(['post', 'put', 'patch', 'delete']);
const CSRF_ENDPOINT = '/auth/csrf';
const DEFAULT_CSRF_HEADER = 'X-XSRF-TOKEN';

let csrfState = null;
let csrfInFlightPromise = null;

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

function setRequestHeader(config, headerName, value) {
  if (typeof config.headers?.set === 'function') {
    config.headers.set(headerName, value);
    return;
  }
  config.headers = {
    ...(config.headers || {}),
    [headerName]: value,
  };
}

function clearContentTypeHeader(config) {
  if (!config?.headers) {
    return;
  }
  if (typeof config.headers.delete === 'function') {
    config.headers.delete('Content-Type');
    return;
  }
  delete config.headers['Content-Type'];
  delete config.headers['content-type'];
}

function isMutatingMethod(method) {
  return MUTATING_HTTP_METHODS.has(String(method || '').toLowerCase());
}

function isCsrfFailure(error) {
  const status = error?.response?.status;
  const message = error?.response?.data?.message;
  return (
    status === 403 &&
    typeof message === 'string' &&
    message.toLowerCase().includes('security token')
  );
}

/**
 * Clears any in-memory CSRF token state (for example on logout).
 */
export function clearCsrfToken() {
  csrfState = null;
  csrfInFlightPromise = null;
}

/**
 * Fetches and caches the CSRF header token from the backend CORS-protected endpoint.
 */
export async function fetchCsrfToken(forceRefresh = false) {
  if (!forceRefresh && csrfState?.token) {
    return csrfState;
  }
  if (forceRefresh) {
    csrfState = null;
    csrfInFlightPromise = null;
  }
  if (csrfInFlightPromise) {
    return csrfInFlightPromise;
  }

  let pendingPromise;
  pendingPromise = api
    .get(CSRF_ENDPOINT)
    .then((response) => {
      const data = response?.data || {};
      if (typeof data.token === 'string' && data.token.length > 0) {
        csrfState = {
          token: data.token,
          headerName: data.headerName || DEFAULT_CSRF_HEADER,
        };
      }
      return csrfState;
    })
    .finally(() => {
      if (csrfInFlightPromise === pendingPromise) {
        csrfInFlightPromise = null;
      }
    });

  csrfInFlightPromise = pendingPromise;
  return pendingPromise;
}

let unauthorizedHandler = null;

/**
 * Registers a callback invoked when an authenticated API call returns 401 Unauthorized.
 */
export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === 'function' ? handler : null;
}

api.interceptors.request.use(async (config) => {
  if (typeof FormData !== 'undefined' && config?.data instanceof FormData) {
    clearContentTypeHeader(config);
  }

  const url = config?.url || '';
  if (!isMutatingMethod(config?.method) || url.includes(CSRF_ENDPOINT) || config?._skipCsrf) {
    return config;
  }

  let tokenInfo = csrfState;
  if (!tokenInfo?.token) {
    try {
      tokenInfo = await fetchCsrfToken();
    } catch {
      tokenInfo = null;
    }
  }

  if (tokenInfo?.token) {
    setRequestHeader(config, tokenInfo.headerName || DEFAULT_CSRF_HEADER, tokenInfo.token);
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error?.response?.status;
    const originalRequest = error?.config;
    const url = originalRequest?.url || '';

    if (
      originalRequest &&
      !originalRequest._csrfRetried &&
      isMutatingMethod(originalRequest.method) &&
      !url.includes(CSRF_ENDPOINT) &&
      isCsrfFailure(error)
    ) {
      originalRequest._csrfRetried = true;
      try {
        const refreshed = await fetchCsrfToken(true);
        if (refreshed?.token) {
          setRequestHeader(
            originalRequest,
            refreshed.headerName || DEFAULT_CSRF_HEADER,
            refreshed.token
          );
          return api.request(originalRequest);
        }
      } catch {
        // Fall through to reject with the original response error
      }
    }

    const isAuthProbeOrLogin =
      url.includes('/auth/me') || url.includes('/auth/login') || url.includes('/auth/register');

    if (status === 401 && !isAuthProbeOrLogin && unauthorizedHandler) {
      unauthorizedHandler();
    }
    return Promise.reject(error);
  }
);

export default api;
