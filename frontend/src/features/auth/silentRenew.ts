import { userManager } from './oidc';

void userManager.signinSilentCallback().catch((error: unknown) => {
  console.error('Ошибка обновления сессии через silent renew', error);
});
