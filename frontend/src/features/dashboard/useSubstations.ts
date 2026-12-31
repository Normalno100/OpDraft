import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';

export function useSubstations() {
  return useQuery({
    queryKey: ['substations', { size: 100 }],
    queryFn: async () => {
      const { data, error } = await api.GET('/substations', {
        params: { query: { page: 0, size: 100 } },
      });
      if (error) {
        throw error;
      }
      return data?.content ?? [];
    },
    staleTime: 5 * 60_000,
  });
}
