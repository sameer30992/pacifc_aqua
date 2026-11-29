/**
 * Empty (मिला) applies only to returnable jars — not bottles, pouches, accessories.
 * Matches product.unit from catalog (jar) and common name/category fallbacks.
 */
export function productAllowsEmpty(product) {
  if (!product) return false
  const unit = String(product.unit || '').trim().toLowerCase()
  if (unit === 'jar') return true
  if (unit === 'bottle' || unit === 'pouch' || unit === 'pcs' || unit === 'pc') return false
  const cat = String(product.category || '').trim().toLowerCase()
  const name = String(product.name || product.productName || '').trim().toLowerCase()
  if (/\b(bottle|pouch|dispenser|ml|ltr(?!\s*jar)|liter)/i.test(`${cat} ${name}`)) return false
  return /\bjar\b/.test(cat) || /\bjar\b/.test(name) || /20\s*l/.test(name) || /chill/.test(name)
}
