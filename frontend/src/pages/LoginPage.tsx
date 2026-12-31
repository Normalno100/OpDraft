import { Alert, Button, Card, Flex, Spin, Typography } from 'antd';
import { useEffect, useRef } from 'react';
import { Navigate, useLocation, type Location } from 'react-router-dom';
import { AUTH_ERROR_MESSAGE, startLogin } from '../features/auth/oidc';
import { useAuth } from '../features/auth/useAuth';
import { useAuthStore } from '../stores/authStore';

interface LoginLocationState {
  from?: Location;
}

export function LoginPage() {
  const location = useLocation();
  const { status, error } = useAuth();
  const setError = useAuthStore((state) => state.setError);
  const startedRef = useRef(false);

  const from = (location.state as LoginLocationState | null)?.from;
  const returnTo = from ? `${from.pathname}${from.search}${from.hash}` : '/';

  useEffect(() => {
    if (status !== 'unauthenticated' || startedRef.current) {
      return;
    }
    startedRef.current = true;
    void startLogin(returnTo).catch((err: unknown) => {
      console.error('Ошибка перенаправления на Keycloak', err);
      startedRef.current = false;
      setError(AUTH_ERROR_MESSAGE);
    });
  }, [returnTo, setError, status]);

  if (status === 'loading') {
    return (
      <Flex align="center" justify="center" style={{ minHeight: '100vh' }}>
        <Spin size="large" />
      </Flex>
    );
  }

  if (status === 'authenticated') {
    return <Navigate to={returnTo} replace />;
  }

  const handleRetry = () => {
    setError(null);
    startedRef.current = true;
    void startLogin(returnTo).catch((err: unknown) => {
      console.error('Ошибка перенаправления на Keycloak', err);
      startedRef.current = false;
      setError(AUTH_ERROR_MESSAGE);
    });
  };

  return (
    <Flex
      align="center"
      justify="center"
      style={{ minHeight: '100vh', padding: 24, background: '#f5f7fa' }}
    >
      <Card style={{ width: 420, maxWidth: '100%' }}>
        <Flex vertical gap={16}>
          <div>
            <Typography.Title level={3} style={{ marginBottom: 4 }}>
              OpDraft
            </Typography.Title>
            <Typography.Text type="secondary">
              Система поддержки разработки бланков переключений
            </Typography.Text>
          </div>
          {error ? (
            <Alert type="error" showIcon message="Вход не выполнен" description={error} />
          ) : (
            <Flex align="center" gap={8}>
              <Spin size="small" />
              <Typography.Text type="secondary">
                Перенаправление на сервер авторизации…
              </Typography.Text>
            </Flex>
          )}
          <Button type="primary" block onClick={handleRetry}>
            Войти через Keycloak
          </Button>
        </Flex>
      </Card>
    </Flex>
  );
}
