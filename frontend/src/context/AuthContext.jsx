import { useCallback, useEffect, useMemo, useState } from 'react';
import { AuthContext } from './authContextInstance';
import { clearCsrfToken, fetchCsrfToken, setUnauthorizedHandler } from '../services/api';
import {
  fetchCurrentUser,
  loginUser,
  logoutUser,
  registerCustomer,
} from '../services/authService';

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  const refreshUser = useCallback(async () => {
    try {
      const profile = await fetchCurrentUser();
      setUser(profile);
      return profile;
    } catch {
      setUser(null);
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshUser();
    fetchCsrfToken().catch(() => null);
  }, [refreshUser]);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUser(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const login = useCallback(async (credentials) => {
    const authData = await loginUser(credentials);
    await fetchCsrfToken(true).catch(() => null);
    setUser(authData.user);
    return authData.user;
  }, []);

  const register = useCallback(async (payload) => {
    const authData = await registerCustomer(payload);
    await fetchCsrfToken(true).catch(() => null);
    setUser(authData.user);
    return authData.user;
  }, []);

  const logout = useCallback(async () => {
    try {
      await logoutUser();
    } finally {
      clearCsrfToken();
      setUser(null);
    }
  }, []);

  const invalidateLocalSession = useCallback(() => {
    clearCsrfToken();
    setUser(null);
  }, []);

  const value = useMemo(
    () => ({
      user,
      loading,
      isAuthenticated: Boolean(user),
      isAdmin: user?.role === 'ADMIN',
      isCustomer: user?.role === 'CUSTOMER',
      login,
      register,
      logout,
      invalidateLocalSession,
      refreshUser,
    }),
    [user, loading, login, register, logout, invalidateLocalSession, refreshUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
