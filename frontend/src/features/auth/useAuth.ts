import { useCallback } from 'react';
import { useAuthStore, type AppRole } from '../../stores/authStore';
import { logout, startLogin } from './oidc';

export function useAuth() {
  const user = useAuthStore((state) => state.user);
  const roles = useAuthStore((state) => state.roles);
  const status = useAuthStore((state) => state.status);
  const error = useAuthStore((state) => state.error);

  const hasRole = useCallback((role: AppRole) => roles.includes(role), [roles]);

  return {
    user,
    roles,
    status,
    error,
    isAuthenticated: status === 'authenticated',
    hasRole,
    login: startLogin,
    logout,
  };
}
