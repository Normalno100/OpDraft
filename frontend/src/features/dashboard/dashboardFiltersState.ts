import type { BlankStatus } from '../../api/client';

export interface DashboardFiltersState {
  mine: boolean;
  substationId?: number;
  status?: BlankStatus;
  dateFrom: string;
  dateTo: string;
}

export const DEFAULT_DASHBOARD_FILTERS: DashboardFiltersState = {
  mine: false,
  substationId: undefined,
  status: undefined,
  dateFrom: '',
  dateTo: '',
};

export function hasActiveDashboardFilters(filters: DashboardFiltersState): boolean {
  return (
    filters.mine ||
    filters.substationId !== undefined ||
    filters.status !== undefined ||
    Boolean(filters.dateFrom) ||
    Boolean(filters.dateTo)
  );
}
