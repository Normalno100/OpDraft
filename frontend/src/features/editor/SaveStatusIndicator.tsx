import { Space, Tag, Typography } from 'antd';
import type { SaveStatus } from './useAutoSave';

interface SaveStatusIndicatorProps {
  status: SaveStatus;
  lastSavedAt: Date | null;
}

const STATUS_COLORS: Record<SaveStatus, string> = {
  idle: 'default',
  dirty: 'warning',
  saving: 'processing',
  saved: 'success',
  error: 'error',
  conflict: 'error',
};

function formatSavedTime(date: Date): string {
  return date.toLocaleTimeString('ru-RU', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

export function SaveStatusIndicator({ status, lastSavedAt }: SaveStatusIndicatorProps) {
  const label = (() => {
    switch (status) {
      case 'dirty':
        return 'Есть несохранённые изменения';
      case 'saving':
        return 'Сохранение…';
      case 'saved':
        return lastSavedAt ? `Сохранено в ${formatSavedTime(lastSavedAt)}` : 'Сохранено';
      case 'error':
        return 'Ошибка сохранения';
      case 'conflict':
        return 'Конфликт версий';
      default:
        return 'Нет изменений';
    }
  })();

  return (
    <Space size={8}>
      <Typography.Text type="secondary">Статус сохранения:</Typography.Text>
      <Tag color={STATUS_COLORS[status]} data-testid="save-status">
        {label}
      </Tag>
    </Space>
  );
}
