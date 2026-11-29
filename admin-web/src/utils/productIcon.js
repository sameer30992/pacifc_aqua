/** Infer catalog icon from product name when imagePath is missing. */
function iconFromName(name) {
  const n = String(name || '').toLowerCase()
  if (/chill/.test(n)) return '/assets/products/icon-jar-chilled.png'
  if (/dispens/.test(n)) return '/assets/products/icon-dispenser.png'
  if (/pouch/.test(n)) return '/assets/products/icon-pouch.png'
  if (/250/.test(n)) return '/assets/products/icon-bottle-250ml.png'
  if (/500/.test(n)) return '/assets/products/icon-bottle-500ml.png'
  if (/\b1\s*l|\b1ltr|\b1\s*ltr/.test(n)) return '/assets/products/icon-bottle-1l.png'
  if (/\b2\s*l|\b2ltr|\b2\s*ltr/.test(n)) return '/assets/products/icon-bottle-2l.png'
  if (/20/.test(n) || /jar/.test(n)) return '/assets/products/icon-jar-20l.png'
  return null
}

/** Product thumbnail path with jar fallback (matches admin bill/order widgets). */
export function productIcon(p) {
  if (p?.imagePath) {
    return p.imagePath.startsWith('/') ? p.imagePath : `/${p.imagePath}`
  }
  const inferred = iconFromName(p?.productName || p?.name || p?.label)
  return inferred || '/assets/products/icon-jar-20l.png'
}
