/**
 * Build given (×n) + empty-return (↓n) pills from visit lines.
 * Skips blank 0/0 lines. Shared by admin P&S and field home.
 */
export function visitProductCells(visitOrLines, visitId = null) {
  const lines = Array.isArray(visitOrLines) ? visitOrLines : visitOrLines?.lines || []
  const id = visitId ?? visitOrLines?.id ?? 'v'
  const cells = []
  for (const l of lines) {
    // Visits use qtyDiya; standing daily / order lines use qty
    const given = l.qtyDiya != null ? Number(l.qtyDiya) : Number(l.qty || 0)
    const empty = Number(l.qtyMila || 0)
    const name = l.productName || l.name || 'Product'
    if (given > 0) {
      cells.push({
        key: `g-${id}-${l.productId}`,
        name,
        label: `×${given}`,
        kind: 'given',
        line: l,
      })
    }
    if (empty > 0) {
      cells.push({
        key: `e-${id}-${l.productId}`,
        name: `${name} · empty`,
        label: `↓${empty}`,
        kind: 'empty',
        line: l,
      })
    }
  }
  return cells
}
