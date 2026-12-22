import axiosClient from '../config/axiosClient';
import { clearSession, getToken } from '../config/session';

export { getScopeFromToken, getToken, setToken } from '../config/session';

export const loginApi = async (username, password) => {
  const response = await axiosClient.post('/auth/token', { username, password }, { noAuth: true });
  return response.data;
};

export const logoutApi = async () => {
  const token = getToken();
  try {
    if (token) {
      const response = await axiosClient.post('/auth/logout', { token });
      return response.data;
    }
  } finally {
    clearSession();
  }
};
