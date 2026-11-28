import { Platform } from 'react-native';

// Override with EXPO_PUBLIC_API_URL for a physical device or another development host.
export const API_URL = process.env.EXPO_PUBLIC_API_URL ?? (Platform.OS === 'android' ? 'http://10.0.2.2:8091' : 'http://localhost:8091');

export async function api<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    headers: { Accept: 'application/json', ...(options.body ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}), ...options.headers },
  });
  if (!response.ok) {
    const body = await response.text();
    if (response.status === 401) {
      if (path === '/api/v1/auth/login') throw new Error('E-posta veya parola hatalı.');
      throw new Error('Oturum süresi dolmuş. Lütfen tekrar giriş yap.');
    }
    throw new Error(body || `Sunucu isteği başarısız (${response.status})`);
  }
  return response.json() as Promise<T>;
}
