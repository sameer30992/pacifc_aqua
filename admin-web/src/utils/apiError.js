/** Prefer API `{ message }` / field `details`; fall back to a clear default. */
export function apiErrorMessage(error, fallback = 'Something went wrong') {
  const data = error?.response?.data
  if (data?.details && typeof data.details === 'object') {
    const parts = Object.entries(data.details)
      .filter(([, msg]) => typeof msg === 'string' && msg.trim())
      .map(([field, msg]) => `${humanField(field)}: ${msg.trim()}`)
    if (parts.length) return parts.join(' · ')
  }
  if (typeof data?.message === 'string' && data.message.trim()) return data.message.trim()
  if (typeof data === 'string' && data.trim()) return data.trim()
  if (error?.message && !String(error.message).startsWith('Request failed')) {
    return error.message
  }
  return fallback
}

function humanField(field) {
  const map = {
    avatarPath: 'Profile picture',
    imagePath: 'Product image',
    defaultRate: 'Rate',
    cityArea: 'City / area',
    phoneOrEmail: 'Phone or email',
    currentPassword: 'Current password',
    newPassword: 'New password',
  }
  if (map[field]) return map[field]
  if (!field) return 'Field'
  return field.charAt(0).toUpperCase() + field.slice(1)
}
