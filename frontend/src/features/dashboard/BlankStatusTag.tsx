import { Tag } from 'antd';
import type { BlankStatus } from '../../api/client';
import { BLANK_STATUS_COLORS, BLANK_STATUS_LABELS } from './dashboardConstants';

interface BlankStatusTagProps {
  status: BlankStatus;
}

export function BlankStatusTag({ status }: BlankStatusTagProps) {
  return <Tag color={BLANK_STATUS_COLORS[status]}>{BLANK_STATUS_LABELS[status]}</Tag>;
}
