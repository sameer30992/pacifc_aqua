package com.pacificaqua.product;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.MoneyLimits;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.StockPurchase;
import com.pacificaqua.domain.enums.StockPurchaseSource;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.StockPurchaseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FifoInventoryService {
  private final StockPurchaseRepository purchases;
  private final ProductRepository products;

  public FifoInventoryService(StockPurchaseRepository purchases, ProductRepository products) {
    this.purchases = purchases;
    this.products = products;
  }

  @Transactional
  public StockPurchase recordPurchase(
      Product product, int qty, BigDecimal amountPaidOverride, String note) {
    if (qty <= 0) throw ApiException.badRequest("Purchase qty must be > 0");
    BigDecimal unitCost = product.getCostRate() == null ? BigDecimal.ZERO : product.getCostRate();
    BigDecimal amountPaid =
        amountPaidOverride != null
            ? amountPaidOverride
            : unitCost.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
    if (amountPaid.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiException.badRequest("Amount paid cannot be negative");
    }
    MoneyLimits.requireInRange(amountPaid, "Amount paid");
    if (qty > 0) {
      unitCost =
          amountPaid
              .divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP);
    }
    MoneyLimits.requireInRange(unitCost, "Buy price");
    return saveLayer(
        product.getId(),
        StockPurchaseSource.PURCHASE,
        qty,
        unitCost,
        amountPaid,
        Instant.now(),
        note);
  }

  @Transactional
  public StockPurchase recordRestock(Long productId, int qty, BigDecimal unitCost, String note) {
    if (qty <= 0) return null;
    BigDecimal cost = unitCost == null ? BigDecimal.ZERO : unitCost.max(BigDecimal.ZERO);
    MoneyLimits.requireInRange(cost, "Restock unit cost");
    BigDecimal amount = cost.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
    return saveLayer(
        productId,
        StockPurchaseSource.RESTOCK,
        qty,
        cost,
        amount,
        Instant.now(),
        note);
  }

  /**
   * Consume oldest layers first. Returns total COGS for {@code qty} units.
   * If layers are short, synthesizes an OPENING layer at the product buy price.
   */
  @Transactional
  public BigDecimal consume(Long productId, int qty) {
    if (qty <= 0) return BigDecimal.ZERO;
    ensureCoverage(productId, qty);
    List<StockPurchase> layers =
        purchases.findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(
            productId, 0);
    int left = qty;
    BigDecimal cogs = BigDecimal.ZERO;
    for (StockPurchase layer : layers) {
      if (left <= 0) break;
      int take = Math.min(left, layer.getQtyRemaining());
      if (take <= 0) continue;
      cogs = cogs.add(layer.getUnitCost().multiply(BigDecimal.valueOf(take)));
      layer.setQtyRemaining(layer.getQtyRemaining() - take);
      left -= take;
    }
    if (left > 0) {
      throw ApiException.badRequest("Not enough cost layers for product stock");
    }
    return cogs.setScale(2, RoundingMode.HALF_UP);
  }

  private void ensureCoverage(Long productId, int need) {
    List<StockPurchase> layers =
        purchases.findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(
            productId, 0);
    int available = layers.stream().mapToInt(StockPurchase::getQtyRemaining).sum();
    if (available >= need) return;
    int shortfall = need - available;
    Product product =
        products.findById(productId).orElseThrow(() -> ApiException.notFound("Product not found"));
    BigDecimal unit =
        product.getCostRate() == null ? BigDecimal.ZERO : product.getCostRate();
    saveLayer(
        productId,
        StockPurchaseSource.OPENING,
        shortfall,
        unit,
        unit.multiply(BigDecimal.valueOf(shortfall)).setScale(2, RoundingMode.HALF_UP),
        Instant.now(),
        "Auto-opening for FIFO");
  }

  private StockPurchase saveLayer(
      Long productId,
      StockPurchaseSource source,
      int qty,
      BigDecimal unitCost,
      BigDecimal amountPaid,
      Instant at,
      String note) {
    StockPurchase sp = new StockPurchase();
    sp.setProductId(productId);
    sp.setSource(source);
    sp.setQty(qty);
    sp.setQtyRemaining(qty);
    sp.setUnitCost(unitCost);
    sp.setAmountPaid(amountPaid);
    sp.setPurchasedAt(at);
    sp.setNote(note);
    return purchases.save(sp);
  }
}
