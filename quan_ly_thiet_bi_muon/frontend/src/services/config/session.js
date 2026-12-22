import { jwtDecode } from 'jwt-decode';

const key = 'accessToken';

// Client-side routing only. The server validates the signature, account and permissions.
export const getScopeFromToken = (token) => {
  if (!token) return [];
  try {
    const { exp, uid, scope } = jwtDecode(token);
    if (!uid || !Number.isFinite(exp) || exp * 1000 <= Date.now() || typeof scope !== 'string') {
      return [];
    }
    return scope.split(/\s+/).filter(Boolean);
  } catch {
    return [];
  }
};

export const getToken = () => {
  const token = sessionStorage.getItem(key);
  return getScopeFromToken(token).length ? token : null;
};

export const setToken = (token) => sessionStorage.setItem(key, token);

export const clearSession = () => {
  sessionStorage.removeItem(key);
  window.dispatchEvent(new Event('tokenChanged'));
};

export const homeFor = (scopes) => {
  if (scopes.includes('ROLE_ADMIN')) return '/admin';
  if (scopes.includes('ROLE_TECHNICIAN')) return '/technician';
  return '/';
};
