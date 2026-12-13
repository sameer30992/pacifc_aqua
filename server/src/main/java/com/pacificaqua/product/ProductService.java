package com.pacificaqua.product;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.common.MoneyLimits;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.StockPurchase;
import com.pacificaqua.domain.enums.EntityStatus;
import com.pacificaqua.domain.enums.StockPurchaseSource;
import com.pacificaqua.product.ProductDtos.ProductRequest;
import com.pacificaqua.product.ProductDtos.ProductResponse;
import com.pacificaqua.product.ProductDtos.PsSummaryResponse;
import com.pacificaqua.product.ProductDtos.PurchaseResponse;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.StockPurchaseRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final long LIST_CACHE_TTL_MS = 30_000L;
  private static final long PS_CACHE_TTL_MS = 15_000L;

  private final ProductRepository products;
  private final StockPurchaseRepository stockPurchases;
  private final FifoInventoryService fifo;
  private final AvatarStorageService images;

  @PersistenceContext
  private EntityManager em;

  private final Object listCacheLock = new Object();
  private volatile List<ProductResponse> cachedActiveList;
  private volatile long cachedActiveListAtMs;
  private final Object psCacheLock = new Object();
  private volatile String cachedPsKey;
  private volatile PsSummaryResponse cachedPsSummary;
  private volatile long cachedPsAtMs;

  public ProductService(
      ProductRepository products,
      StockPurchaseRepository stockPurchases,
      FifoInventoryService fifo,
      AvatarStorageService images) {
    this.products = products;
    this.stockPurchases = stockPurchases;
    this.fifo = fifo;
    this.images = images;
  }

  @Transactional(readOnly = true)
  public List<ProductResponse> list(boolean activeOnly) {
    if (activeOnly) {
      long now = System.currentTimeMillis();
      List<ProductResponse> hit = cachedActiveList;
      if (hit != null && now - cachedActiveListAtMs < LIST_CACHE_TTL_MS) {
        return hit;
      }
      synchronized (listCacheLock) {
        now = System.currentTimeMillis();
        hit = cachedActiveList;
        if (hit != null && now - cachedActiveListAtMs < LIST_CACHE_TTL_MS) {
          return hit;
        }
        List<ProductResponse> built =
            products.findByStatusOrderByNameAsc(EntityStatus.ACTIVE).stream()
                .map(this::toDto)
                .toList();
        cachedActiveList = built;
        cachedActiveListAtMs = now;
        return built;
      }
    }
    return products.findAllByOrderByNameAsc().stream().map(this::toDto).toList();
  }

  private void bustProductCaches() {
    cachedActiveList = null;
    cachedActiveListAtMs = 0L;
    cachedPsSummary = null;
    cachedPsKey = null;
    cachedPsAtMs = 0L;
  }

  @Transactional
  public ProductResponse create(ProductRequest req) {
    Product p = new Product();
    String code = (req.code() == null || req.code().isBlank())
        ? UUID.randomUUID().toString().substring(0, 8)
        : req.code().trim().toLowerCase(Locale.ROOT);
    if (products.existsByCode(code)) throw ApiException.conflict("Product code exists");
    p.setCode(code);
    apply(p, req);
    if (p.getStatus() == null) p.setStatus(EntityStatus.ACTIVE);
    Product saved = products.save(p);
    if (saved.getStock() != null && saved.getStock() > 0) {
      fifo.recordPurchase(saved, saved.getStock(), null, "Initial stock");
    }
    bustProductCaches();
    return toDto(saved);
  }

  @Transactional
  public ProductResponse update(Long id, ProductRequest req) {
    Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
    int oldStock = p.getStock() == null ? 0 : p.getStock();
    apply(p, req);
    Product saved = products.save(p);
    int newStock = saved.getStock() == null ? 0 : saved.getStock();
    applyStockDelta(saved, oldStock, newStock, null);
    bustProductCaches();
    return toDto(saved);
  }

  @Transactional
  public ProductResponse setStock(Long id, int stock, BigDecimal amountPaid) {
    if (stock < 0) throw ApiException.badRequest("Stock cannot be negative");
    Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
    int oldStock = p.getStock() == null ? 0 : p.getStock();
    p.setStock(stock);
    Product saved = products.save(p);
    applyStockDelta(saved, oldStock, stock, amountPaid);
    bustProductCaches();
    return toDto(saved);
  }

  @Transactional
  public void remove(Long id) {
    Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
    p.setStatus(EntityStatus.DEACTIVATED);
    products.save(p);
    bustProductCaches();
  }

  @Transactional(readOnly = true)
  public List<PurchaseResponse> listPurchases(String from, String to, Long productId) {
    InstantRange range = parseRange(from, to);
    List<StockPurchase> rows =
        stockPurchases.findPurchasesInRange(
            range.from(), range.to(), productId, StockPurchaseSource.PURCHASE);
    Map<Long, Product> byId = new HashMap<>();
    java.util.Set<Long> ids = new java.util.HashSet<>();
    for (StockPurchase sp : rows) {
      if (sp.getProductId() != null) ids.add(sp.getProductId());
    }
    for (Product p : products.findAllById(ids)) {
      byId.put(p.getId(), p);
    }
    return rows.stream()
        .map(
            sp -> {
              Product p = byId.get(sp.getProductId());
              return new PurchaseResponse(
                  sp.getId(),
                  sp.getProductId(),
                  p != null ? p.getName() : "Product #" + sp.getProductId(),
                  p != null ? p.getUnit() : null,
                  p != null ? p.getCaseQty() : null,
                  sp.getQty(),
                  sp.getUnitCost(),
                  sp.getAmountPaid(),
                  sp.getPurchasedAt(),
                  sp.getNote());
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public PsSummaryResponse psSummary(String from, String to, Long productId) {
    String key = String.valueOf(from) + "|" + String.valueOf(to) + "|" + String.valueOf(productId);
    long now = System.currentTimeMillis();
    PsSummaryResponse hit = cachedPsSummary;
    if (hit != null && key.equals(cachedPsKey) && now - cachedPsAtMs < PS_CACHE_TTL_MS) {
      return hit;
    }
    synchronized (psCacheLock) {
      now = System.currentTimeMillis();
      hit = cachedPsSummary;
      if (hit != null && key.equals(cachedPsKey) && now - cachedPsAtMs < PS_CACHE_TTL_MS) {
        return hit;
      }
      PsSummaryResponse built = buildPsSummary(from, to, productId);
      cachedPsSummary = built;
      cachedPsKey = key;
      cachedPsAtMs = now;
      return built;
    }
  }

  private PsSummaryResponse buildPsSummary(String from, String to, Long productId) {
    InstantRange range = parseRange(from, to);
    List<StockPurchase> buys =
        stockPurchases.findPurchasesInRange(
            range.from(), range.to(), productId, StockPurchaseSource.PURCHASE);
    int purchasedQty = buys.stream().mapToInt(StockPurchase::getQty).sum();
    BigDecimal amountPaid =
        buys.stream()
            .map(StockPurchase::getAmountPaid)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    String sql =
        """
        SELECT
          COALESCE(SUM(vl.qty_diya), 0),
          COALESCE(SUM(vl.line_amount), 0),
          COALESCE(SUM(vl.cogs_snap), 0)
        FROM visit_lines vl
        INNER JOIN visits v ON v.id = vl.visit_id
        WHERE v.status = 'ACTIVE'
          AND v.visit_at >= :fromTs
          AND v.visit_at < :toTs
        """
            + (productId != null ? " AND vl.product_id = :productId" : "");
    Query q = em.createNativeQuery(sql);
    q.setParameter("fromTs", java.sql.Timestamp.from(range.from()));
    q.setParameter("toTs", java.sql.Timestamp.from(range.to()));
    if (productId != null) q.setParameter("productId", productId);
    Object[] row = (Object[]) q.getSingleResult();
    int soldQty = ((Number) row[0]).intValue();
    BigDecimal income = toMoney(row[1]);
    BigDecimal cogs = toMoney(row[2]);
    BigDecimal margin = income.subtract(cogs);
    return new PsSummaryResponse(purchasedQty, amountPaid, soldQty, income, cogs, margin);
  }

  private void applyStockDelta(Product product, int oldStock, int newStock, BigDecimal amountPaid) {
    int delta = newStock - oldStock;
    if (delta > 0) {
      fifo.recordPurchase(product, delta, amountPaid, "Stock increase");
    } else if (delta < 0) {
      fifo.consume(product.getId(), -delta);
    }
  }

  private void apply(Product p, ProductRequest req) {
    p.setName(req.name().trim());
    String unit = req.unit().trim();
    p.setUnit(unit);
    String category =
        req.category() != null && !req.category().isBlank()
            ? req.category().trim()
            : categoryFromUnit(unit);
    p.setCategory(category);
    MoneyLimits.requireInRange(req.defaultRate(), "Sell price");
    p.setDefaultRate(req.defaultRate());
    p.setCaseQty(normalizeCaseQty(req.caseQty()));
    BigDecimal cost = req.costRate() == null ? BigDecimal.ZERO : req.costRate();
    if (cost.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiException.badRequest("Buy price cannot be negative");
    }
    MoneyLimits.requireInRange(cost, "Buy price");
    p.setCostRate(cost);
    if (req.stock() != null) p.setStock(req.stock());
    if (req.status() != null) p.setStatus(req.status());
    if (req.imagePath() != null) {
      String previous = p.getImagePath();
      p.setImagePath(
          images.persistProduct(req.imagePath().isBlank() ? null : req.imagePath(), previous));
    }
  }

  private static String categoryFromUnit(String unit) {
    String u = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
    return switch (u) {
      case "bottle" -> "Bottle";
      case "pouch" -> "Pouch";
      case "pcs", "pc" -> "Accessory";
      default -> "Jar";
    };
  }

  private static Integer normalizeCaseQty(Integer caseQty) {
    if (caseQty == null || caseQty <= 1) return null;
    if (caseQty > 10_000) {
      throw ApiException.badRequest("Box quantity is too large");
    }
    return caseQty;
  }

  private static BigDecimal unitRate(Product p) {
    Integer qty = p.getCaseQty();
    if (qty == null || qty <= 1 || p.getDefaultRate() == null) return null;
    return p.getDefaultRate().divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP);
  }

  private ProductResponse toDto(Product p) {
    return new ProductResponse(
        p.getId(),
        p.getCode(),
        p.getName(),
        p.getCategory(),
        p.getUnit(),
        p.getDefaultRate(),
        p.getCaseQty(),
        unitRate(p),
        p.getCostRate(),
        p.getStock(),
        p.getStatus(),
        p.getImagePath());
  }

  private InstantRange parseRange(String from, String to) {
    return new InstantRange(resolveRangeStart(from), resolveRangeEndExclusive(to));
  }

  private Instant resolveRangeStart(String raw) {
    if (raw == null || raw.isBlank()) {
      return LocalDate.now(ZONE).withDayOfMonth(1).atStartOfDay(ZONE).toInstant();
    }
    String s = raw.trim();
    if (s.length() == 10) {
      return LocalDate.parse(s).atStartOfDay(ZONE).toInstant();
    }
    return parseInstant(s);
  }

  private Instant resolveRangeEndExclusive(String raw) {
    if (raw == null || raw.isBlank()) {
      return LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    }
    String s = raw.trim();
    if (s.length() == 10) {
      return LocalDate.parse(s).plusDays(1).atStartOfDay(ZONE).toInstant();
    }
    return parseInstant(s).plusMillis(1);
  }

  private Instant parseInstant(String raw) {
    String s = raw.trim().replace(' ', '+');
    try {
      return Instant.parse(s);
    } catch (Exception ignored) {
      try {
        return java.time.OffsetDateTime.parse(s).toInstant();
      } catch (Exception ex) {
        throw ApiException.badRequest("Invalid date range: " + raw);
      }
    }
  }

  private static BigDecimal toMoney(Object raw) {
    if (raw == null) return BigDecimal.ZERO;
    if (raw instanceof BigDecimal bd) return bd;
    return new BigDecimal(raw.toString()).setScale(2, RoundingMode.HALF_UP);
  }

  private record InstantRange(Instant from, Instant to) {}
}
