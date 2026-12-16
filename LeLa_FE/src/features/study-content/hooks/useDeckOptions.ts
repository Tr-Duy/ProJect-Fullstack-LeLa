import { useInfiniteQuery } from '@tanstack/react-query';
import { decksApi } from '../api/decks.api';
import type { DeckResponse } from '../../../shared/types/lela';
import { queryKeys } from '../../../shared/lib/queryKeys';

export function useDeckOptions(search = '') {
  const query = useInfiniteQuery({
    queryKey: [...queryKeys.decks.options, search],
    queryFn: ({ pageParam }) => decksApi.getAll({
      search: search || undefined,
      page: pageParam,
      size: 100,
      sortBy: 'createdAt',
      direction: 'desc',
    }),
    initialPageParam: 0,
    getNextPageParam: (lastPage, pages) =>
      pages.length < lastPage.totalPages ? pages.length : undefined,
    staleTime: 0,
    refetchOnWindowFocus: true,
  });

  return {
    ...query,
    decks: (query.data?.pages.flatMap(page => page.content) ?? []) as DeckResponse[],
  };
}
