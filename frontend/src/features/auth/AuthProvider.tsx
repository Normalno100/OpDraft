import { useEffect, type ReactNode } from 'react';
import { useAuthStore } from '../../stores/authStore';
import { AUTH_ERROR_MESSAGE, userManager } from './oidc';

interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps) {
  const setAuthenticated = useAuthStore((state) => state.setAuthenticated);
  const setUnauthenticated = useAuthStore((state) => state.setUnauthenticated);
  const setError = useAuthStore((state) => state.setError);

  useEffect(() => {
    let active = true;

    const syncUser = async () => {
      try {
        let user = await userManager.getUser();
        if (user?.expired) {
          user = await userManager.signinSilent();
        }
        if (!active) {
          return;
        }
        if (user && !user.expired) {
          setAuthenticated(user);
        } else {
          setUnauthenticated();
        }
      } catch (error) {
        console.error('Не удалось восстановить сессию пользователя', error);
        if (active) {
          setUnauthenticated();
        }
      }
    };

    const unsubscribe = [
      userManager.events.addUserLoaded((user) => {
        if (active) {
          setAuthenticated(user);
        }
      }),
      userManager.events.addUserUnloaded(() => {
        if (active) {
          setUnauthenticated();
        }
      }),
      userManager.events.addUserSignedOut(() => {
        if (active) {
          setUnauthenticated();
        }
      }),
      userManager.events.addAccessTokenExpired(() => {
        if (!active) {
          return;
        }
        void userManager.signinSilent().catch(() => {
          if (active) {
            setUnauthenticated();
            setError(AUTH_ERROR_MESSAGE);
          }
        });
      }),
      userManager.events.addSilentRenewError(() => {
        if (active) {
          setError(AUTH_ERROR_MESSAGE);
        }
      }),
    ];

    void syncUser();

    return () => {
      active = false;
      unsubscribe.forEach((off) => off());
    };
  }, [setAuthenticated, setError, setUnauthenticated]);

  return <>{children}</>;
}
