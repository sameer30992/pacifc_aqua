/** Prefer API `{ message }` body; fall back to a clear default. */
export function apiErrorMessage(error, fallback = 'Something went wrong') {
  const data = error?.response?.data
  if (typeof data?.message === 'string' && data.message.trim()) return data.message.trim()
  if (typeof data === 'string' && data.trim()) return data.trim()
  if (error?.message && !String(error.message).startsWith('Request failed')) {
    return error.message
  }
  return fallback
}
