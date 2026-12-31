import type { BlankStatus } from '../../api/client';

export const BLANK_STATUS_ORDER: BlankStatus[] = [
  'DRAFT',
  'UNDER_VERIFICATION',
  'NEEDS_CORRECTION',
  'ON_APPROVAL',
  'APPROVED',
  'IN_EXECUTION',
  'COMPLETED',
];

export const BLANK_STATUS_LABELS: Record<BlankStatus, string> = {
  DRAFT: 'Черновик',
  UNDER_VERIFICATION: 'На верификации',
  NEEDS_CORRECTION: 'Требует доработки',
  ON_APPROVAL: 'На утверждении',
  APPROVED: 'Утверждён',
  IN_EXECUTION: 'В исполнении',
  COMPLETED: 'Завершён',
};

export const BLANK_STATUS_COLORS: Record<BlankStatus, string> = {
  DRAFT: 'default',
  UNDER_VERIFICATION: 'processing',
  NEEDS_CORRECTION: 'error',
  ON_APPROVAL: 'warning',
  APPROVED: 'success',
  IN_EXECUTION: 'blue',
  COMPLETED: 'success',
};

export function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return '—';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return new Intl.DateTimeFormat('ru-RU', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}
