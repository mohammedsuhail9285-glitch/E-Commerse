import { useContext } from 'react';
import { AuthContext } from '../context/authContextInstance';

/**
 * Custom hook to access authenticated user state and auth actions from {@link AuthProvider}.
 */
export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider.');
  }
  return context;
}

export default useAuth;
