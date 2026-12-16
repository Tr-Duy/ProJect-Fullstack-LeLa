export const queryKeys = {
  decks: {
    all: ['decks'] as const,
    options: ['decks', 'options'] as const,
    admin: ['decks-admin'] as const,
    adminOptions: ['admin-decks'] as const,
    explore: ['explore-decks'] as const,
    typingGame: ['typing-game-decks'] as const,
    detail: ['deck'] as const,
    enrollments: ['my-deck-enrollments-all'] as const,
  },
  quizzes: {
    admin: ['admin-quizzes'] as const,
    learner: ['quizzes'] as const,
  },
  dashboard: {
    admin: ['admin-metrics'] as const,
  },
};

export async function invalidateDeckData(queryClient: {
  invalidateQueries: (filters: { queryKey: readonly unknown[] }) => Promise<unknown>;
}) {
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.all }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.admin }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.adminOptions }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.explore }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.typingGame }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.detail }),
    queryClient.invalidateQueries({ queryKey: queryKeys.decks.enrollments }),
    queryClient.invalidateQueries({ queryKey: queryKeys.quizzes.admin }),
    queryClient.invalidateQueries({ queryKey: queryKeys.quizzes.learner }),
    queryClient.invalidateQueries({ queryKey: queryKeys.dashboard.admin }),
  ]);
}
