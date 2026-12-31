import { UserManager, WebStorageStateStore, type UserManagerSettings } from 'oidc-client-ts';

const origin = window.location.origin;

function envValue(value: string | undefined, fallback: string): string {
  const normalized = value?.trim();
  return normalized ? normalized : fallback;
}

export const AUTH_ERROR_MESSAGE =
  'Не удалось выполнить вход. Проверьте доступность сервера авторизации и попробуйте ещё раз.';

export const oidcSettings: UserManagerSettings = {
  authority: envValue(import.meta.env.VITE_OIDC_AUTHORITY, 'http://localhost:8085/realms/opdraft'),
  client_id: envValue(import.meta.env.VITE_OIDC_CLIENT_ID, 'opdraft-frontend'),
  redirect_uri: envValue(import.meta.env.VITE_OIDC_REDIRECT_URI, `${origin}/auth/callback`),
  post_logout_redirect_uri: envValue(
    import.meta.env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI,
    `${origin}/`,
  ),
  silent_redirect_uri: envValue(
    import.meta.env.VITE_OIDC_SILENT_REDIRECT_URI,
    `${origin}/silent-renew.html`,
  ),
  response_type: 'code',
  scope: envValue(import.meta.env.VITE_OIDC_SCOPE, 'openid profile email'),
  automaticSilentRenew: true,
  monitorSession: false,
  loadUserInfo: false,
  userStore: new WebStorageStateStore({ store: window.localStorage }),
};

export const userManager = new UserManager(oidcSettings);

export async function startLogin(returnTo = '/'): Promise<void> {
  await userManager.signinRedirect({ state: { returnTo } });
}

export async function logout(): Promise<void> {
  await userManager.signoutRedirect({
    post_logout_redirect_uri: oidcSettings.post_logout_redirect_uri,
  });
}

export function safeReturnTo(state: unknown): string {
  if (typeof state !== 'object' || state === null || !('returnTo' in state)) {
    return '/';
  }
  const value = (state as { returnTo?: unknown }).returnTo;
  if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')) {
    return value;
  }
  return '/';
}
