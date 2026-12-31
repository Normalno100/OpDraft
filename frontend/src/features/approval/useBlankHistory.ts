import { useQuery } from '@tanstack/react-query';
import { getBlankHistory } from './approvalApi';

export function useBlankHistory(id: number | null) {
  return useQuery({
    queryKey: ['blank-history', id],
    enabled: id !== null,
    queryFn: () => getBlankHistory(id as number),
  });
}
