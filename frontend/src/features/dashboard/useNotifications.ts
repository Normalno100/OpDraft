import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';

export function useNotifications() {
  return useQuery({
    queryKey: ['notifications'],
    queryFn: async () => {
      const { data, error } = await api.GET('/notifications');
      if (error) {
        throw error;
      }
      return data ?? [];
    },
  });
}
