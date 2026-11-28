import * as SecureStore from 'expo-secure-store';
import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { API_URL, api } from '../network/api';
import type { LoginResult, User } from '../types';

type AuthContextValue = { token: string | null; user: User | null; loading: boolean; login(email: string, password: string): Promise<void>; logout(): Promise<void> };
const AuthContext = createContext<AuthContextValue | null>(null);
const TOKEN_KEY = 'dronewatch.access-token';
const USER_KEY = 'dronewatch.user';

export function AuthProvider({ children }: React.PropsWithChildren) {
  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    (async () => {
      try {
        const [savedToken, savedUser] = await Promise.all([SecureStore.getItemAsync(TOKEN_KEY), SecureStore.getItemAsync(USER_KEY)]);
        if (savedToken && savedUser) { setToken(savedToken); setUser(JSON.parse(savedUser) as User); }
      } catch { await SecureStore.deleteItemAsync(TOKEN_KEY); await SecureStore.deleteItemAsync(USER_KEY); }
      finally { setLoading(false); }
    })();
  }, []);
  const value = useMemo<AuthContextValue>(() => ({
    token, user, loading,
    async login(email, password) {
      const result = await api<LoginResult>('/api/v1/auth/login', { method: 'POST', body: JSON.stringify({ email: email.trim(), password }) });
      await Promise.all([SecureStore.setItemAsync(TOKEN_KEY, result.accessToken), SecureStore.setItemAsync(USER_KEY, JSON.stringify(result.user))]);
      setToken(result.accessToken); setUser(result.user);
    },
    async logout() { await Promise.all([SecureStore.deleteItemAsync(TOKEN_KEY), SecureStore.deleteItemAsync(USER_KEY)]); setToken(null); setUser(null); },
  }), [token, user, loading]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() { const value = useContext(AuthContext); if (!value) throw new Error('useAuth must be used inside AuthProvider'); return value; }
export { API_URL };
