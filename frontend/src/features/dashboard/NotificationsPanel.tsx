import { Alert, Button, Empty, List, Space, Tag, Typography } from 'antd';
import { problemMessage, type NotificationDto } from '../../api/client';
import { formatDateTime } from './dashboardConstants';

interface NotificationsPanelProps {
  items: NotificationDto[];
  isPending: boolean;
  isError: boolean;
  error: unknown;
  onRetry: () => void;
}

const NOTIFICATION_LABELS: Record<NotificationDto['type'], string> = {
  APPROVAL_REQUIRED: 'Утверждение',
  DRAFT_READY: 'Черновик OpDraft',
};

const NOTIFICATION_COLORS: Record<NotificationDto['type'], string> = {
  APPROVAL_REQUIRED: 'orange',
  DRAFT_READY: 'blue',
};

export function NotificationsPanel({
  items,
  isPending,
  isError,
  error,
  onRetry,
}: NotificationsPanelProps) {
  if (isPending) {
    return (
      <div role="status">
        <Space direction="vertical" align="center" style={{ width: '100%', padding: 24 }}>
          <Typography.Text type="secondary">Загрузка уведомлений…</Typography.Text>
        </Space>
      </div>
    );
  }

  if (isError) {
    return (
      <Alert
        type="error"
        showIcon
        message="Не удалось загрузить уведомления"
        description={problemMessage(error, 'Проверьте соединение с сервером и попробуйте ещё раз.')}
        action={
          <Button size="small" onClick={onRetry}>
            Повторить
          </Button>
        }
      />
    );
  }

  if (items.length === 0) {
    return <Empty description="Уведомлений пока нет" />;
  }

  return (
    <List<NotificationDto>
      dataSource={items}
      rowKey="id"
      renderItem={(notification) => (
        <List.Item key={notification.id}>
          <Space direction="vertical" size={4} style={{ width: '100%' }}>
            <Space wrap size="small">
              <Typography.Text strong>{notification.title}</Typography.Text>
              <Tag color={NOTIFICATION_COLORS[notification.type]}>
                {NOTIFICATION_LABELS[notification.type]}
              </Tag>
            </Space>
            <Typography.Text>{notification.message}</Typography.Text>
            <Typography.Text type="secondary">
              {formatDateTime(notification.createdAt)}
            </Typography.Text>
          </Space>
        </List.Item>
      )}
    />
  );
}
