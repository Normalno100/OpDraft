import { useState } from 'react';
import { Alert, Card, Col, Row, Skeleton, Space, Tag, Typography } from 'antd';
import { problemMessage } from '../api/client';
import { useAppConfig } from '../features/config/useAppConfig';
import { BlankList } from '../features/dashboard/BlankList';
import { DashboardFilters } from '../features/dashboard/DashboardFilters';
import {
  DEFAULT_DASHBOARD_FILTERS,
  hasActiveDashboardFilters,
  type DashboardFiltersState,
} from '../features/dashboard/dashboardFiltersState';
import { NotificationsPanel } from '../features/dashboard/NotificationsPanel';
import { TasksPanel } from '../features/dashboard/TasksPanel';
import { useBlanks } from '../features/dashboard/useBlanks';
import { useNotifications } from '../features/dashboard/useNotifications';
import { useSubstations } from '../features/dashboard/useSubstations';
import { useTasks } from '../features/dashboard/useTasks';

export function DashboardPage() {
  const configQuery = useAppConfig();
  const [filters, setFilters] = useState<DashboardFiltersState>(DEFAULT_DASHBOARD_FILTERS);
  const hasActiveFilters = hasActiveDashboardFilters(filters);

  const substationsQuery = useSubstations();
  const blanksQuery = useBlanks({
    mine: filters.mine,
    substationId: filters.substationId,
    status: filters.status,
    dateFrom: filters.dateFrom || undefined,
    dateTo: filters.dateTo || undefined,
  });
  const tasksQuery = useTasks({
    mine: filters.mine,
    substationId: filters.substationId,
  });
  const notificationsQuery = useNotifications();

  const substations = substationsQuery.data ?? [];
  const substationNames = new Map<number, string>();
  for (const substation of substations) {
    if (typeof substation.id === 'number' && typeof substation.name === 'string') {
      substationNames.set(substation.id, substation.name);
    }
  }

  const updateFilters = (patch: Partial<DashboardFiltersState>) => {
    setFilters((previous) => ({ ...previous, ...patch }));
  };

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
        <Col xs={24} xl={15}>
          <Card title="Список бланков" size="small">
            <Space direction="vertical" size="middle" style={{ width: '100%' }}>
              <DashboardFilters
                filters={filters}
                substations={substations}
                substationsLoading={substationsQuery.isPending}
                substationsError={substationsQuery.isError}
                onChange={updateFilters}
                onReset={() => setFilters(DEFAULT_DASHBOARD_FILTERS)}
              />
              <BlankList
                items={blanksQuery.data ?? []}
                isPending={blanksQuery.isPending}
                isError={blanksQuery.isError}
                error={blanksQuery.error}
                hasActiveFilters={hasActiveFilters}
                onRetry={() => void blanksQuery.refetch()}
              />
            </Space>
          </Card>
        </Col>
        <Col xs={24} xl={9}>
          <Card title="Уведомления" size="small">
            <NotificationsPanel
              items={notificationsQuery.data ?? []}
              isPending={notificationsQuery.isPending}
              isError={notificationsQuery.isError}
              error={notificationsQuery.error}
              onRetry={() => void notificationsQuery.refetch()}
            />
          </Card>
        </Col>
      </Row>

      <Card title="Задачи на переключение" size="small">
        <TasksPanel
          items={tasksQuery.data ?? []}
          substationNames={substationNames}
          isPending={tasksQuery.isPending}
          isError={tasksQuery.isError}
          error={tasksQuery.error}
          hasActiveFilters={filters.mine || filters.substationId !== undefined}
          onRetry={() => void tasksQuery.refetch()}
        />
      </Card>
    </Space>
  );
}
