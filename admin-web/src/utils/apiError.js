/** Prefer API `{ message }` / field `details`; fall back to a clear default. */
export function apiErrorMessage(error, fallback = 'Something went wrong') {
  const data = error?.response?.data
  if (data?.details && typeof data.details === 'object') {
    const parts = Object.entries(data.details)
      .filter(([, msg]) => typeof msg === 'string' && msg.trim())
      .map(([field, msg]) => `${humanField(field)}: ${humanConstraintMessage(field, msg.trim())}`)
    if (parts.length) return parts.join(' · ')
  }
  if (typeof data?.message === 'string' && data.message.trim()) {
    return humanizeTopMessage(data.message.trim())
  }
  if (typeof data === 'string' && data.trim()) return data.trim()
  if (error?.message && !String(error.message).startsWith('Request failed')) {
    return error.message
  }
  return fallback
}

/** Turn raw jakarta @Size byte/char counts into MB for image fields. */
function humanConstraintMessage(field, msg) {
  if (
    (field === 'avatarPath' || field === 'imagePath') &&
    /^size must be between\b/i.test(msg)
  ) {
    return 'must be under 2.5 MB'
  }
  return msg
}

function humanizeTopMessage(message) {
  return message.replace(
    /^(Profile picture|Product image):\s*size must be between\s+\d+\s+and\s+\d+$/i,
    '$1: must be under 2.5 MB',
  )
}

function humanField(field) {
  const map = {
    avatarPath: 'Profile picture',
    imagePath: 'Product image',
    defaultRate: 'Rate',
    amountPaid: 'Amount collected',
    amount: 'Amount',
    cityArea: 'City / area',
    phoneOrEmail: 'Phone or email',
    currentPassword: 'Current password',
    newPassword: 'New password',
  }
  if (map[field]) return map[field]
  if (!field) return 'Field'
  return field.charAt(0).toUpperCase() + field.slice(1)
}
