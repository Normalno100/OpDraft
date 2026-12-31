import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';

export function useAppConfig() {
  return useQuery({
    queryKey: ['config'],
    queryFn: async () => {
      const { data, error } = await api.GET('/config');
      if (error) {
        throw error;
      }
      if (!data) {
        throw new Error('Пустой ответ конфигурации');
      }
      return data;
    },
  });
}
