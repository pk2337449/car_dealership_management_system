import { createContext, useMemo, useState, useEffect } from 'react';
import { getApiBase } from '../utils/api';

const AuthContext = createContext({
  user: null,
  token: null,
  login: async () => {},
  register: async () => {},
  logout: () => {},
});

/**
 * Decodes and parses a JWT payload string to extract claims (subject, role, expiration).
 * Connected to: LocalStorage JWT token storage
 * Requires: Standard base64 JWT token string
 */
const parseJwt = (token) => {
  try {
    const base64Url = token.split('.')[1];
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
    const jsonPayload = decodeURIComponent(
      atob(base64)
        .split('')
        .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
        .join('')
    );
    return JSON.parse(jsonPayload);
  } catch {
    return null;
  }
};

async function submitCredentials(action, email, password) {
  const res = await fetch(`${getApiBase()}/auth/${action}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const data = await res.json();
  if (!res.ok) {
    const fallback = action === 'login' ? 'Login failed' : 'Registration failed';
    throw new Error(data.detail || fallback);
  }
  return data;
}

export const AuthProvider = ({ children }) => {
  const [token, setToken] = useState(() => localStorage.getItem('token') || null);
  const user = useMemo(() => {
    const payload = token && parseJwt(token);
    if (!payload || !(payload.exp * 1000 > Date.now())) return null;
    return { email: payload.sub, role: payload.role, id: payload.id };
  }, [token]);

  useEffect(() => {
    if (token && !user) {
      localStorage.removeItem('token');
      setToken(null);
    }
  }, [token, user]);

  const login = async (email, password) => {
    const data = await submitCredentials('login', email, password);
    localStorage.setItem('token', data.access_token);
    setToken(data.access_token);
    return data;
  };

  const register = (email, password) => submitCredentials('register', email, password);

  /**
   * Clears saved token from local storage and resets user authentication state.
   * Connected to: Navbar Logout button
   * Requires: None
   */
  const logout = () => {
    localStorage.removeItem('token');
    setToken(null);
  };

  return (
    <AuthContext.Provider value={{ token, user, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export default AuthContext;
