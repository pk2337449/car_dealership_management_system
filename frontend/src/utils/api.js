export const getApiBase = () => {
  const configured = import.meta.env.VITE_API_BASE_URL?.trim().replace(/\/+$/, '');
  if (configured) {
    // Accept either a service origin or an explicit API path.
    return /^https?:\/\/[^/]+$/i.test(configured) ? configured + '/api' : configured;
  }
  if (typeof window !== 'undefined') {
    const hostname = window.location.hostname;
    if (hostname && hostname !== 'localhost' && hostname !== '127.0.0.1') {
      return 'https://pw-dealership.onrender.com/api';
    }
  }
  return 'http://localhost:8000/api';
};
