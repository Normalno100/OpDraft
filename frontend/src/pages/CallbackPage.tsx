import { Button, Result, Spin } from 'antd';
import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AUTH_ERROR_MESSAGE, safeReturnTo, userManager } from '../features/auth/oidc';
import { useAuthStore } from '../stores/authStore';

export function CallbackPage() {
  const navigate = useNavigate();
  const setAuthenticated = useAuthStore((state) => state.setAuthenticated);
  const [error, setError] = useState<string | null>(null);
  const processedRef = useRef(false);

  useEffect(() => {
    if (processedRef.current) {
      return;
    }
    processedRef.current = true;

    const completeLogin = async () => {
      try {
        const user = await userManager.signinRedirectCallback();
        setAuthenticated(user);
        navigate(safeReturnTo(user.state), { replace: true });
      } catch (err) {
        console.error('Ошибка обработки ответа Keycloak', err);
        setError(AUTH_ERROR_MESSAGE);
      }
    };

    void completeLogin();
  }, [navigate, setAuthenticated]);

  if (error) {
    return (
      <Result
        status="error"
        title="Не удалось завершить вход"
        subTitle={error}
        extra={
          <Button type="primary" onClick={() => navigate('/login', { replace: true })}>
            Повторить вход
          </Button>
        }
      />
    );
  }

  return (
    <div
      style={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Spin size="large" tip="Завершение входа…">
        <div style={{ minHeight: 80, minWidth: 80 }} />
      </Spin>
    </div>
  );
}
