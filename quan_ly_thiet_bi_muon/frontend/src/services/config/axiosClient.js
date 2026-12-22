import axios from 'axios';
import { clearSession, getToken } from './session';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8081/thietbi247/api';

const axiosClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
});

axiosClient.interceptors.request.use((config) => {
  const token = !config.noAuth && getToken();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

axiosClient.interceptors.response.use(
  (response) => response,
  (error) => {
    // A 403 keeps the session. A late response for a previous token must not log out a new user.
    const sent = error.config?.headers?.Authorization;
    if (error.response?.status === 401 && sent && sent === `Bearer ${getToken()}`) {
      clearSession();
      window.location.replace('/login');
    }
    return Promise.reject(error);
  }
);

export default axiosClient;
