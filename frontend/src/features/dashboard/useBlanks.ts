import { useQuery } from '@tanstack/react-query';
import { api, type BlankStatus } from '../../api/client';
import type { operations } from '../../api/opdraft-api';

export interface BlankFilters {
  mine: boolean;
  substationId?: number;
  status?: BlankStatus;
  dateFrom?: string;
  dateTo?: string;
}

type ListBlanksQuery = NonNullable<operations['listBlanks']['parameters']['query']>;

export function useBlanks(filters: BlankFilters) {
  return useQuery({
    queryKey: ['blanks', filters],
    queryFn: async () => {
      const query: ListBlanksQuery = {};
      if (filters.mine) {
        query.mine = true;
      }
      if (filters.substationId !== undefined) {
        query.substationId = filters.substationId;
      }
      if (filters.status) {
        query.status = filters.status;
      }
      if (filters.dateFrom) {
        query.dateFrom = filters.dateFrom;
      }
      if (filters.dateTo) {
        query.dateTo = filters.dateTo;
      }
      const { data, error } = await api.GET('/blanks', { params: { query } });
      if (error) {
        throw error;
      }
      return data ?? [];
    },
  });
}
