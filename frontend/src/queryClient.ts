import { QueryClient } from '@tanstack/react-query'
import { ApiError } from './api/client'
import { onSignOut } from './api/session'

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // a 4xx answer will not change by asking again
      retry: (count, error) => count < 2 && !(error instanceof ApiError && error.status >= 400 && error.status < 500),
    },
  },
})

// the next person on this computer must not see the previous user's patients
onSignOut(() => queryClient.clear())
