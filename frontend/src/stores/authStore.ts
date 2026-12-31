import type { User } from 'oidc-client-ts';
import { create } from 'zustand';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated';

export type AppRole = 'OPERATOR' | 'DISPATCHER' | 'ENGINEER' | 'ADMIN';

interface AuthState {
  user: User | null;
  roles: AppRole[];
  status: AuthStatus;
  error: string | null;
  setAuthenticated: (user: User) => void;
  setUnauthenticated: () => void;
  setStatus: (status: AuthStatus) => void;
  setError: (error: string | null) => void;
  reset: () => void;
}

function extractRoles(user: User): AppRole[] {
  const profile = user.profile as Record<string, unknown>;
  const realmAccess = profile.realm_access as { roles?: unknown } | undefined;
  if (!Array.isArray(realmAccess?.roles)) {
    return [];
  }
  return realmAccess.roles.filter((role): role is AppRole => typeof role === 'string');
}

export const useAuthStore = create<AuthState>((set) => ({
  user: null,
  roles: [],
  status: 'loading',
  error: null,
  setAuthenticated: (user) =>
    set({
      user,
      roles: extractRoles(user),
      status: 'authenticated',
      error: null,
    }),
  setUnauthenticated: () =>
    set({
      user: null,
      roles: [],
      status: 'unauthenticated',
    }),
  setStatus: (status) => set({ status }),
  setError: (error) => set({ error }),
  reset: () =>
    set({
      user: null,
      roles: [],
      status: 'unauthenticated',
      error: null,
    }),
}));
