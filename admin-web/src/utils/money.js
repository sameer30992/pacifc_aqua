/** Matches server DECIMAL(12,2) / MoneyLimits.MAX */
export const MAX_MONEY = 9_999_999_999.99
export const MAX_MONEY_LABEL = '₹9,99,99,99,999.99'

export function moneyInRange(amount) {
  const n = Number(amount)
  if (!Number.isFinite(n)) return false
  return Math.abs(n) <= MAX_MONEY
}

/** Returns an error string when out of range, otherwise ''. */
export function moneyRangeError(amount, label = 'Amount collected') {
  if (moneyInRange(amount)) return ''
  return `${label} is too large (max ${MAX_MONEY_LABEL})`
}
