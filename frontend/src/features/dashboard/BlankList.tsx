import { Alert, Button, Empty, List, Space, Tag, Typography } from 'antd';
import { Link } from 'react-router-dom';
import { problemMessage, type BlankListItemDto } from '../../api/client';
import { BlankStatusTag } from './BlankStatusTag';
import { formatDateTime } from './dashboardConstants';

interface BlankListProps {
  items: BlankListItemDto[];
  isPending: boolean;
  isError: boolean;
  error: unknown;
  hasActiveFilters: boolean;
  onRetry: () => void;
}

export function BlankList({
  items,
  isPending,
  isError,
  error,
  hasActiveFilters,
  onRetry,
}: BlankListProps) {
  if (isPending) {
    return (
      <div role="status">
        <Space direction="vertical" align="center" style={{ width: '100%', padding: 24 }}>
          <Typography.Text type="secondary">Загрузка списка бланков…</Typography.Text>
        </Space>
      </div>
    );
  }

  if (isError) {
    return (
      <Alert
        type="error"
        showIcon
        message="Не удалось загрузить список бланков"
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
    return (
      <Empty
        description={hasActiveFilters ? 'По выбранным фильтрам бланков нет' : 'Бланков пока нет'}
      />
    );
  }

  return (
    <List<BlankListItemDto>
      dataSource={items}
      rowKey="id"
      renderItem={(blank) => (
        <List.Item key={blank.id}>
          <List.Item.Meta
            title={
              <Space wrap size="small">
                <Link
                  to={
                    blank.status === 'ON_APPROVAL'
                      ? `/blanks/${blank.id}/approval`
                      : `/blanks/${blank.id}`
                  }
                >
                  <Typography.Text strong>{blank.title}</Typography.Text>
                </Link>
                <BlankStatusTag status={blank.status} />
                {blank.requiresManualEdit && <Tag color="orange">Ручной режим</Tag>}
              </Space>
            }
            description={
              <Space wrap size="small" split={<span>·</span>}>
                <span>№{blank.id}</span>
                <span>{blank.substationName}</span>
                <span>Автор: {blank.createdBy}</span>
                <span>Создан: {formatDateTime(blank.createdAt)}</span>
              </Space>
            }
          />
        </List.Item>
      )}
    />
  );
}
