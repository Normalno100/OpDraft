import createClient, { type Middleware } from 'openapi-fetch';
import { userManager } from '../features/auth/oidc';
import type { components, paths } from './opdraft-api';

export type ApiProblem = components['schemas']['Problem'];
export type ConfigDto = components['schemas']['ConfigDto'];
export type BlankListItemDto = components['schemas']['BlankListItemDto'];
export type BlankStatus = BlankListItemDto['status'];
export type TaskDto = components['schemas']['TaskDto'];
export type NotificationDto = components['schemas']['NotificationDto'];
export type SubstationDto = components['schemas']['Substation'];

export const api = createClient<paths>({
  baseUrl: (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, ''),
});

const authMiddleware: Middleware = {
  async onRequest({ request }) {
    try {
      let user = await userManager.getUser();
      if (user?.expired) {
        user = await userManager.signinSilent();
      }
      if (user?.access_token) {
        request.headers.set('Authorization', `Bearer ${user.access_token}`);
      }
    } catch (error) {
      console.warn('Не удалось получить токен доступа', error);
    }
    return request;
  },
};

api.use(authMiddleware);

export function isApiProblem(value: unknown): value is ApiProblem {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return (
    typeof candidate.title === 'string' &&
    typeof candidate.status === 'number' &&
    typeof candidate.detail === 'string'
  );
}

export function problemMessage(error: unknown, fallback: string): string {
  if (isApiProblem(error)) {
    return error.detail.trim() || error.title.trim() || fallback;
  }
  return fallback;
}
