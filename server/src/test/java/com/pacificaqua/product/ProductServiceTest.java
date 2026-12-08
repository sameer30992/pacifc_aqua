package com.pacificaqua.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.StockPurchase;
import com.pacificaqua.domain.enums.EntityStatus;
import com.pacificaqua.domain.enums.StockPurchaseSource;
import com.pacificaqua.product.ProductDtos.ProductRequest;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.StockPurchaseRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductServiceTest {


  @Mock ProductRepository products;
  @Mock StockPurchaseRepository stockPurchases;
  @Mock FifoInventoryService fifo;
  @Mock AvatarStorageService images;
  @Mock EntityManager em;
  @Mock Query nativeQuery;

  @InjectMocks ProductService service;

  @BeforeEach
  void injectEm() {
    ReflectionTestUtils.setField(service, "em", em);
  }

  @Test
  void listActiveOnly() {
    Product p = jarProduct();
    when(products.findByStatusOrderByNameAsc(EntityStatus.ACTIVE)).thenReturn(List.of(p));
    assertEquals(1, service.list(true).size());
  }

  @Test
  void createRejectsDuplicateCode() {
    when(products.existsByCode("jar")).thenReturn(true);
    var req = request("jar", 10);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createWithInitialStockRecordsFifo() {
    when(products.existsByCode("jar")).thenReturn(false);
    when(images.persistProduct(any(), any())).thenReturn(null);
    when(products.save(any(Product.class))).thenAnswer(inv -> {
      Product p = inv.getArgument(0);
      p.setId(1L);
      return p;
    });
    var req = new ProductRequest("jar", "Jar", null, "jar", BigDecimal.TEN, null, BigDecimal.ONE, 5, null, null);
    service.create(req);
    verify(fifo).recordPurchase(any(Product.class), eq(5), eq(null), eq("Initial stock"));
  }

  @Test
  void setStockNegativeRejected() {
    when(products.findById(1L)).thenReturn(Optional.of(jarProduct()));
    assertThrows(ApiException.class, () -> service.setStock(1L, -1, null));
  }

  @Test
  void removeDeactivates() {
    Product p = jarProduct();
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    service.remove(1L);
    assertEquals(EntityStatus.DEACTIVATED, p.getStatus());
  }

  @Test
  void listPurchases() {
    StockPurchase sp = new StockPurchase();
    org.springframework.test.util.ReflectionTestUtils.setField(sp, "id", 1L);
    sp.setProductId(1L);
    sp.setQty(2);
    sp.setUnitCost(BigDecimal.ONE);
    sp.setAmountPaid(BigDecimal.TEN);
    sp.setPurchasedAt(Instant.now());
    when(stockPurchases.findPurchasesInRange(any(), any(), eq(null), eq(StockPurchaseSource.PURCHASE)))
        .thenReturn(List.of(sp));
    when(products.findById(1L)).thenReturn(Optional.of(jarProduct()));
    assertEquals(1, service.listPurchases(null, null, null).size());
  }

  @Test
  void psSummaryUsesNativeQuery() {
    when(stockPurchases.findPurchasesInRange(any(), any(), eq(null), eq(StockPurchaseSource.PURCHASE)))
        .thenReturn(List.of());
    when(em.createNativeQuery(anyString())).thenReturn(nativeQuery);
    when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
    when(nativeQuery.getSingleResult()).thenReturn(new Object[] {3, BigDecimal.TEN, BigDecimal.ONE});
    var summary = service.psSummary(null, null, null);
    assertEquals(3, summary.soldQty());
  }

  @Test
  void listInactiveIncludesAll() {
    when(products.findAllByOrderByNameAsc()).thenReturn(List.of(jarProduct()));
    assertEquals(1, service.list(false).size());
  }

  @Test
  void createAutoGeneratesCode() {
    when(products.existsByCode(any())).thenReturn(false);
    when(images.persistProduct(any(), any())).thenReturn(null);
    when(products.save(any(Product.class))).thenAnswer(inv -> {
      Product p = inv.getArgument(0);
      p.setId(2L);
      return p;
    });
    var req =
        new ProductRequest(null, "Bottle", null, "bottle", BigDecimal.TEN, null, BigDecimal.ONE, 0, null, null);
    assertNotNull(service.create(req).code());
  }

  @Test
  void updateStockDecreaseConsumesFifo() {
    Product p = jarProduct();
    p.setStock(8);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    when(images.persistProduct(any(), any())).thenReturn(null);
    var req = new ProductRequest("jar", "Jar", null, "jar", BigDecimal.TEN, null, BigDecimal.ONE, 5, null, null);
    service.update(1L, req);
    verify(fifo).consume(1L, 3);
  }

  @Test
  void setStockIncrease() {
    Product p = jarProduct();
    p.setStock(2);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    service.setStock(1L, 6, BigDecimal.TEN);
    verify(fifo).recordPurchase(p, 4, BigDecimal.TEN, "Stock increase");
  }

  @Test
  void removeNotFound() {
    when(products.findById(99L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.remove(99L));
  }

  @Test
  void psSummaryWithProductFilter() {
    when(stockPurchases.findPurchasesInRange(any(), any(), eq(1L), eq(StockPurchaseSource.PURCHASE)))
        .thenReturn(List.of());
    when(em.createNativeQuery(anyString())).thenReturn(nativeQuery);
    when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
    when(nativeQuery.getSingleResult()).thenReturn(new Object[] {1, BigDecimal.ONE, BigDecimal.ONE});
    assertEquals(1, service.psSummary("2026-01-01", "2026-01-31", 1L).soldQty());
  }

  @Test
  void listPurchasesUnknownProductName() {
    StockPurchase sp = new StockPurchase();
    ReflectionTestUtils.setField(sp, "id", 2L);
    sp.setProductId(99L);
    sp.setQty(1);
    sp.setUnitCost(BigDecimal.ONE);
    sp.setAmountPaid(BigDecimal.ONE);
    sp.setPurchasedAt(Instant.now());
    when(stockPurchases.findPurchasesInRange(any(), any(), eq(null), eq(StockPurchaseSource.PURCHASE)))
        .thenReturn(List.of(sp));
    when(products.findById(99L)).thenReturn(Optional.empty());
    assertTrue(service.listPurchases("2026-01-01", "2026-01-31", null).get(0).productName().startsWith("Product"));
  }

  @Test
  void createRejectsNegativeBuyPrice() {
    when(products.existsByCode("x")).thenReturn(false);
    var req =
        new ProductRequest("x", "X", null, "pcs", BigDecimal.TEN, null, BigDecimal.ONE.negate(), 0, null, null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void updateStockDeltaIncrease() {
    Product p = jarProduct();
    p.setStock(5);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    when(images.persistProduct(any(), any())).thenReturn(null);
    var req = new ProductRequest("jar", "Jar", null, "jar", BigDecimal.TEN, null, BigDecimal.ONE, 8, null, null);
    service.update(1L, req);
    verify(fifo).recordPurchase(any(Product.class), eq(3), eq(null), eq("Stock increase"));
  }

  @Test
  void listAllProducts() {
    when(products.findAllByOrderByNameAsc()).thenReturn(List.of(jarProduct()));
    assertEquals(1, service.list(false).size());
  }

  @Test
  void setStockIncreaseRecordsFifoWithAmount() {
    Product p = jarProduct();
    p.setStock(2);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    service.setStock(1L, 5, new BigDecimal("30.00"));
    verify(fifo).recordPurchase(any(Product.class), eq(3), eq(new BigDecimal("30.00")), eq("Stock increase"));
  }

  @Test
  void setStockDecreaseConsumesFifo() {
    Product p = jarProduct();
    p.setStock(10);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.save(p)).thenReturn(p);
    when(fifo.consume(1L, 4)).thenReturn(new BigDecimal("8.00"));
    service.setStock(1L, 6, null);
    verify(fifo).consume(1L, 4);
  }

  @Test
  void setStockNotFound() {
    when(products.findById(99L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.setStock(99L, 1, null));
  }

  @Test
  void updateNotFound() {
    when(products.findById(99L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.update(99L, request("jar", 1)));
  }

  private static Product jarProduct() {
    Product p = new Product();
    p.setId(1L);
    p.setCode("jar");
    p.setName("20L Jar");
    p.setCategory("Jar");
    p.setUnit("jar");
    p.setDefaultRate(BigDecimal.TEN);
    p.setCostRate(BigDecimal.ONE);
    p.setStock(10);
    p.setStatus(EntityStatus.ACTIVE);
    return p;
  }

  private static ProductRequest request(String code, int stock) {
    return new ProductRequest(code, "Jar", null, "jar", BigDecimal.TEN, null, BigDecimal.ONE, stock, null, null);
  }

}
