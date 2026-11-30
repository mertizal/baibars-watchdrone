import { api } from '../api';

describe('api', () => {
  const fetchMock = jest.fn();
  beforeEach(() => {
    fetchMock.mockReset();
    global.fetch = fetchMock;
  });

  it('sends bearer auth and parses successful JSON', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => ({ id: 'drone-1' }) });
    await expect(api('/api/v1/drones/drone-1', {}, 'jwt-token')).resolves.toEqual({ id: 'drone-1' });
    expect(fetchMock).toHaveBeenCalledWith(expect.stringContaining('/api/v1/drones/drone-1'), expect.objectContaining({
      headers: expect.objectContaining({ Authorization: 'Bearer jwt-token', Accept: 'application/json' }),
    }));
  });

  it('shows the login-specific message for invalid credentials', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 401, text: async () => '' });
    await expect(api('/api/v1/auth/login', { method: 'POST' })).rejects.toThrow('E-posta veya parola hatalı.');
  });

  it('asks the user to log in again when an authenticated request returns 401', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 401, text: async () => '' });
    await expect(api('/api/v1/fleets', {}, 'expired')).rejects.toThrow('Oturum süresi dolmuş. Lütfen tekrar giriş yap.');
  });

  it('preserves the backend forbidden response for 403', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 403, text: async () => 'Forbidden' });
    await expect(api('/api/v1/operators', {}, 'operator-jwt')).rejects.toThrow('Forbidden');
  });
});
