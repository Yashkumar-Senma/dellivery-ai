import {
  createContext,
  useContext,
  useState,
  useCallback,
  useMemo,
} from 'react';

import { opsApi } from '../api/opsApi';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [apiKey, setApiKey] = useState(null);

  const login = useCallback(async (credential) => {
    const key = credential.trim();

    if (!key || key.length > 4096) {
      throw new Error('Please enter a valid sandbox API key.');
    }

    // Validate credentials against the backend before login.
    await opsApi.getSummary(key);

    setApiKey(key);
  }, []);

  const logout = useCallback(() => {
    setApiKey(null);
  }, []);

  const value = useMemo(() => ({
    apiKey,
    isAuthenticated: Boolean(apiKey),
    login,
    logout,
  }), [apiKey, login, logout]);

  return (
    <AuthContext.Provider value={value}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);

  if (!context) {
    throw new Error('useAuth must be used inside AuthProvider.');
  }

  return context;
}