import { Alert, Card, Col, Empty, Row, Skeleton, Space, Tag, Typography } from 'antd';
import { problemMessage } from '../api/client';
import { useAppConfig } from '../features/config/useAppConfig';

export function DashboardPage() {
  const configQuery = useAppConfig();

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <div>
        <Typography.Title level={2} style={{ marginBottom: 4 }}>
          Дашборд
        </Typography.Title>
        <Typography.Text type="secondary">
          Бланки переключений, задачи и уведомления
        </Typography.Text>
      </div>

      <Card title="Состояние контуров" size="small">
        {configQuery.isPending ? (
          <Skeleton active paragraph={{ rows: 1 }} />
        ) : configQuery.isError ? (
          <Alert
            type="warning"
            showIcon
            message="Не удалось получить конфигурацию"
            description={problemMessage(
              configQuery.error,
              'Сервер конфигурации недоступен. Доступен только ручной режим работы.',
            )}
          />
        ) : (
          <Space wrap size={16}>
            <Space>
              <Typography.Text>ИИ-контур:</Typography.Text>
              {configQuery.data.aiAvailable ? (
                <Tag color="success">доступен</Tag>
              ) : (
                <Tag color="default">недоступен</Tag>
              )}
            </Space>
            <Space>
              <Typography.Text>Режим:</Typography.Text>
              {configQuery.data.manualMode ? (
                <Tag color="orange">ручной режим</Tag>
              ) : (
                <Tag color="blue">автоматическая генерация</Tag>
              )}
            </Space>
            <Space>
              <Typography.Text>SCADA:</Typography.Text>
              {configQuery.data.scadaAvailable ? (
                <Tag color="success">доступна</Tag>
              ) : (
                <Tag color="default">недоступна</Tag>
              )}
            </Space>
          </Space>
        )}
      </Card>

      <Row gutter={[16, 16]}>
        <Col xs={24} lg={8}>
          <Card title="Бланки по статусам" size="small">
            <Empty description="Список бланков появится в следующих задачах" />
          </Card>
        </Col>
        <Col xs={24} lg={8}>
          <Card title="Задачи на переключение" size="small">
            <Empty description="Карточки задач появятся в следующих задачах" />
          </Card>
        </Col>
        <Col xs={24} lg={8}>
          <Card title="Уведомления" size="small">
            <Empty description="Уведомлений пока нет" />
          </Card>
        </Col>
      </Row>
    </Space>
  );
}
