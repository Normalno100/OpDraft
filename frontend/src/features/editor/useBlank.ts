import { useQuery } from '@tanstack/react-query';
import { getBlankById } from './blankApi';

export function useBlank(id: number | null) {
  return useQuery({
    queryKey: ['blank', id],
    enabled: id !== null,
    queryFn: () => getBlankById(id as number),
  });
}
