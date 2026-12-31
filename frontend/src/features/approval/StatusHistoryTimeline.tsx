import { Alert, Button, Card, Empty, Space, Timeline, Typography } from 'antd';
import { problemMessage } from '../../api/client';
import { BlankStatusTag } from '../dashboard/BlankStatusTag';
import { formatDateTime } from '../dashboard/dashboardConstants';
import { transitionLabel, type BlankStatusHistoryDto } from './approvalTypes';

interface StatusHistoryTimelineProps {
  items: BlankStatusHistoryDto[];
  isPending: boolean;
  isError: boolean;
  error: unknown;
  onRetry: () => void;
}

export function StatusHistoryTimeline({
  items,
  isPending,
  isError,
  error,
  onRetry,
}: StatusHistoryTimelineProps) {
  if (isPending) {
    return (
      <Card size="small" title="Лента истории статусов">
        <div role="status">
          <Typography.Text type="secondary">Загрузка истории статусов…</Typography.Text>
        </div>
      </Card>
    );
  }

  if (isError) {
    return (
      <Card size="small" title="Лента истории статусов">
        <Alert
          type="error"
          showIcon
          message="Не удалось загрузить историю статусов"
          description={problemMessage(
            error,
            'Проверьте соединение с сервером и попробуйте ещё раз.',
          )}
          action={
            <Button size="small" onClick={onRetry}>
              Повторить
            </Button>
          }
        />
      </Card>
    );
  }

  if (items.length === 0) {
    return (
      <Card size="small" title="Лента истории статусов">
        <Empty description="Переходов статуса пока не было" />
      </Card>
    );
  }

  return (
    <Card size="small" title="Лента истории статусов">
      <Timeline
        items={items.map((item, index) => ({
          key: `${item.id}-${index}`,
          color:
            item.transition === 'REJECT' ? 'red' : item.transition === 'APPROVE' ? 'green' : 'blue',
          children: (
            <div data-testid={`status-history-item-${index}`}>
              <Space wrap size="small">
                <Typography.Text strong>{transitionLabel(item.transition)}</Typography.Text>
                <Typography.Text type="secondary" data-testid={`status-history-time-${index}`}>
                  {formatDateTime(item.changedAt)}
                </Typography.Text>
                <Typography.Text data-testid={`status-history-author-${index}`}>
                  Автор: {item.changedBy}
                </Typography.Text>
              </Space>
              <Space wrap size="small" style={{ marginTop: 4 }}>
                {item.fromStatus && <BlankStatusTag status={item.fromStatus} />}
                {item.fromStatus && <span>→</span>}
                <BlankStatusTag status={item.toStatus} />
              </Space>
              {item.comment && (
                <Typography.Paragraph
                  data-testid={`status-history-comment-${index}`}
                  style={{ margin: '4px 0 0' }}
                >
                  {item.comment}
                </Typography.Paragraph>
              )}
            </div>
          ),
        }))}
      />
    </Card>
  );
}
