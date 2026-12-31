import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { operations } from '../../api/opdraft-api';

export interface TaskFilters {
  mine: boolean;
  substationId?: number;
}

type ListTasksQuery = NonNullable<operations['listTasks']['parameters']['query']>;

export function useTasks(filters: TaskFilters) {
  return useQuery({
    queryKey: ['tasks', filters],
    queryFn: async () => {
      const query: ListTasksQuery = {};
      if (filters.mine) {
        query.mine = true;
      }
      if (filters.substationId !== undefined) {
        query.substationId = filters.substationId;
      }
      const { data, error } = await api.GET('/tasks', { params: { query } });
      if (error) {
        throw error;
      }
      return data ?? [];
    },
  });
}
