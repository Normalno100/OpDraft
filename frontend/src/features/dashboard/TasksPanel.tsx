import { Alert, Button, Card, Col, Empty, Row, Space, Tag, Typography } from 'antd';
import { problemMessage, type TaskDto } from '../../api/client';
import { formatDateTime } from './dashboardConstants';

function draftIndicatorLabel(task: TaskDto): string {
  return task.blankId != null ? 'Черновик готов' : 'Черновик не создан';
}

interface TasksPanelProps {
  items: TaskDto[];
  substationNames: Map<number, string>;
  isPending: boolean;
  isError: boolean;
  error: unknown;
  hasActiveFilters: boolean;
  onRetry: () => void;
}

export function TasksPanel({
  items,
  substationNames,
  isPending,
  isError,
  error,
  hasActiveFilters,
  onRetry,
}: TasksPanelProps) {
  if (isPending) {
    return (
      <div role="status">
        <Space direction="vertical" align="center" style={{ width: '100%', padding: 24 }}>
          <Typography.Text type="secondary">Загрузка задач…</Typography.Text>
        </Space>
      </div>
    );
  }

  if (isError) {
    return (
      <Alert
        type="error"
        showIcon
        message="Не удалось загрузить задачи на переключение"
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
        description={hasActiveFilters ? 'По выбранным фильтрам задач нет' : 'Задач пока нет'}
      />
    );
  }

  return (
    <Row gutter={[16, 16]}>
      {items.map((task) => {
        const hasDraft = task.blankId != null;
        return (
          <Col key={task.id} xs={24} md={12} xl={8}>
            <Card
              size="small"
              title={`Задача №${task.id}`}
              extra={
                <Tag color={hasDraft ? 'success' : 'default'}>{draftIndicatorLabel(task)}</Tag>
              }
            >
              <Typography.Paragraph style={{ marginBottom: 8 }}>{task.text}</Typography.Paragraph>
              <Space direction="vertical" size={2}>
                <Typography.Text type="secondary">
                  ПС: {substationNames.get(task.substationId) ?? `ПС №${task.substationId}`}
                </Typography.Text>
                <Typography.Text type="secondary">Автор: {task.createdBy}</Typography.Text>
                <Typography.Text type="secondary">
                  Создана: {formatDateTime(task.createdAt)}
                </Typography.Text>
                {hasDraft && (
                  <Typography.Text type="secondary">Бланк №{task.blankId}</Typography.Text>
                )}
              </Space>
            </Card>
          </Col>
        );
      })}
    </Row>
  );
}
