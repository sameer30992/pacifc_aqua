/**
 * Expand YYYY-MM-DD filter values to full-day Instant params (UTC Z).
 * Day is interpreted in Asia/Kolkata: from 00:00:00.000 → to 23:59:59.999 IST.
 * Uses Z so `+` in offsets is not mangled as a space in query strings.
 */
export function dayRangeParams(fromDate, toDate) {
  return {
    from: fromDate ? istDayBoundToUtcIso(fromDate, '00:00:00.000') : undefined,
    to: toDate ? istDayBoundToUtcIso(toDate, '23:59:59.999') : undefined,
  }
}

function istDayBoundToUtcIso(ymd, time) {
  return new Date(`${ymd}T${time}+05:30`).toISOString()
}
