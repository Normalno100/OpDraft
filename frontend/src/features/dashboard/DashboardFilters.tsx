import { Alert, Button, Checkbox, Input, Select, Space, Typography } from 'antd';
import type { BlankStatus, SubstationDto } from '../../api/client';
import { BLANK_STATUS_LABELS, BLANK_STATUS_ORDER } from './dashboardConstants';
import type { DashboardFiltersState } from './dashboardFiltersState';

interface DashboardFiltersProps {
  filters: DashboardFiltersState;
  substations: SubstationDto[];
  substationsLoading: boolean;
  substationsError: boolean;
  onChange: (patch: Partial<DashboardFiltersState>) => void;
  onReset: () => void;
}

const STATUS_OPTIONS = BLANK_STATUS_ORDER.map((status) => ({
  value: status,
  label: BLANK_STATUS_LABELS[status],
}));

export function DashboardFilters({
  filters,
  substations,
  substationsLoading,
  substationsError,
  onChange,
  onReset,
}: DashboardFiltersProps) {
  const hasActiveFilters =
    filters.mine ||
    filters.substationId !== undefined ||
    filters.status !== undefined ||
    Boolean(filters.dateFrom) ||
    Boolean(filters.dateTo);

  const substationOptions = substations
    .filter(
      (item): item is { id: number; name: string } =>
        typeof item.id === 'number' && typeof item.name === 'string',
    )
    .map((item) => ({ value: item.id, label: item.name }));

  return (
    <Space direction="vertical" size="small" style={{ width: '100%' }}>
      <Space wrap size="middle" align="end">
        <Checkbox
          checked={filters.mine}
          onChange={(event) => onChange({ mine: event.target.checked })}
          style={{ marginBottom: 4 }}
        >
          Мои
        </Checkbox>
        <Space direction="vertical" size={2}>
          <Typography.Text type="secondary">Моя ПС</Typography.Text>
          <Select
            aria-label="Моя ПС"
            placeholder="Все подстанции"
            allowClear
            showSearch
            optionFilterProp="label"
            loading={substationsLoading}
            options={substationOptions}
            value={filters.substationId}
            onChange={(value: number | undefined) => onChange({ substationId: value })}
            style={{ minWidth: 220 }}
          />
        </Space>
        <Space direction="vertical" size={2}>
          <Typography.Text type="secondary">Статус</Typography.Text>
          <Select
            aria-label="Статус"
            placeholder="Все статусы"
            allowClear
            options={STATUS_OPTIONS}
            value={filters.status}
            onChange={(value: BlankStatus | undefined) => onChange({ status: value })}
            style={{ minWidth: 200 }}
          />
        </Space>
        <Space direction="vertical" size={2}>
          <Typography.Text type="secondary">Дата создания</Typography.Text>
          <Space size="small">
            <Input
              aria-label="Дата с"
              type="date"
              value={filters.dateFrom}
              onChange={(event) => onChange({ dateFrom: event.target.value })}
              style={{ width: 150 }}
            />
            <Typography.Text>—</Typography.Text>
            <Input
              aria-label="Дата по"
              type="date"
              value={filters.dateTo}
              onChange={(event) => onChange({ dateTo: event.target.value })}
              style={{ width: 150 }}
            />
          </Space>
        </Space>
        <Button onClick={onReset} disabled={!hasActiveFilters} style={{ marginBottom: 4 }}>
          Сбросить фильтры
        </Button>
      </Space>
      {substationsError && (
        <Alert
          type="warning"
          showIcon
          message="Не удалось загрузить список подстанций. Фильтр «Моя ПС» недоступен."
        />
      )}
    </Space>
  );
}
