import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AuthContext } from './authContextInstance';
import { clearCsrfToken, setUnauthorizedHandler } from '../services/api';
import {
  fetchCurrentUser,
  loginUser,
  logoutUser,
  registerCustomer,
} from '../services/authService';
import { registerSellerAccount } from '../services/sellerService';

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const sessionEpochRef = useRef(0);

  const refreshUser = useCallback(async () => {
    const requestEpoch = sessionEpochRef.current;
    try {
      const profile = await fetchCurrentUser();
      if (sessionEpochRef.current === requestEpoch) {
        setUser(profile);
      }
      return profile;
    } catch {
      if (sessionEpochRef.current === requestEpoch) {
        setUser(null);
      }
      return null;
    } finally {
      if (sessionEpochRef.current === requestEpoch) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    refreshUser();
  }, [refreshUser]);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      sessionEpochRef.current += 1;
      setUser(null);
      setLoading(false);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const login = useCallback(async (credentials) => {
    const authData = await loginUser(credentials);
    sessionEpochRef.current += 1;
    setUser(authData.user);
    setLoading(false);
    return authData.user;
  }, []);

  const register = useCallback(async (payload) => {
    const authData = await registerCustomer(payload);
    sessionEpochRef.current += 1;
    setUser(authData.user);
    setLoading(false);
    return authData.user;
  }, []);

  const registerSeller = useCallback(async (payload) => {
    const authData = await registerSellerAccount(payload);
    sessionEpochRef.current += 1;
    setUser(authData.user);
    setLoading(false);
    return authData;
  }, []);

  const logout = useCallback(async () => {
    sessionEpochRef.current += 1;
    try {
      await logoutUser();
    } finally {
      clearCsrfToken();
      setUser(null);
      setLoading(false);
    }
  }, []);

  const invalidateLocalSession = useCallback(() => {
    sessionEpochRef.current += 1;
    clearCsrfToken();
    setUser(null);
    setLoading(false);
  }, []);

  const value = useMemo(
    () => ({
      user,
      loading,
      isAuthenticated: Boolean(user),
      isAdmin: user?.role === 'ADMIN',
      isCustomer: user?.role === 'CUSTOMER',
      isSeller: user?.role === 'SELLER',
      login,
      register,
      registerSeller,
      logout,
      invalidateLocalSession,
      refreshUser,
    }),
    [user, loading, login, register, registerSeller, logout, invalidateLocalSession, refreshUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
