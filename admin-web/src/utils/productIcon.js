import { resolveMediaUrl } from '@/utils/mediaUrl'

export const PRODUCT_ICON_FALLBACK = '/assets/products/icon-jar-20l.png'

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
    return resolveMediaUrl(p.imagePath.startsWith('/') ? p.imagePath : `/${p.imagePath}`)
  }
  const inferred = iconFromName(p?.productName || p?.name || p?.label)
  return inferred || PRODUCT_ICON_FALLBACK
}

/** `<img @error="onProductIconError">` — swap to bundled jar if upload/CDN fails. */
export function onProductIconError(ev) {
  const img = ev?.target
  if (!img || img.dataset.fallback === '1') return
  img.dataset.fallback = '1'
  img.src = PRODUCT_ICON_FALLBACK
}
