package com.pacificaqua.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.StockPurchase;
import com.pacificaqua.domain.enums.StockPurchaseSource;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.StockPurchaseRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FifoInventoryServiceTest {

  @Mock private StockPurchaseRepository purchases;
  @Mock private ProductRepository products;
  @InjectMocks private FifoInventoryService service;

  private Product product;

  @BeforeEach
  void setUp() {
    product = new Product();
    product.setId(10L);
    product.setCostRate(new BigDecimal("50.00"));
  }

  @Test
  void recordPurchaseComputesFromCostRate() {
    when(purchases.save(any(StockPurchase.class))).thenAnswer(inv -> inv.getArgument(0));

    StockPurchase sp =
        service.recordPurchase(product, 4, null, "stock-in");
    assertEquals(new BigDecimal("200.00"), sp.getAmountPaid());
    assertEquals(new BigDecimal("50.00"), sp.getUnitCost());
    assertEquals(StockPurchaseSource.PURCHASE, sp.getSource());
    assertEquals(4, sp.getQtyRemaining());
  }

  @Test
  void recordPurchaseRejectsInvalidQty() {
    assertThrows(ApiException.class, () -> service.recordPurchase(product, 0, null, null));
  }

  @Test
  void recordPurchaseRejectsNegativeAmount() {
    assertThrows(
        ApiException.class,
        () -> service.recordPurchase(product, 1, new BigDecimal("-1"), null));
  }

  @Test
  void recordRestockNullQtyReturnsNull() {
    assertNull(service.recordRestock(10L, 0, BigDecimal.TEN, "n"));
  }

  @Test
  void recordRestockCreatesLayer() {
    when(purchases.save(any(StockPurchase.class))).thenAnswer(inv -> inv.getArgument(0));
    StockPurchase sp = service.recordRestock(10L, 2, new BigDecimal("12.50"), "note");
    assertEquals(StockPurchaseSource.RESTOCK, sp.getSource());
    assertEquals(new BigDecimal("25.00"), sp.getAmountPaid());
  }

  @Test
  void consumeZeroReturnsZero() {
    assertEquals(BigDecimal.ZERO, service.consume(10L, 0));
  }

  @Test
  void consumeFifoLayers() {
    StockPurchase older = layer(3, new BigDecimal("10.00"));
    StockPurchase newer = layer(5, new BigDecimal("12.00"));
    when(purchases.findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(10L, 0))
        .thenReturn(new ArrayList<>(List.of(older, newer)))
        .thenReturn(new ArrayList<>(List.of(older, newer)));

    BigDecimal cogs = service.consume(10L, 4);
    assertEquals(new BigDecimal("42.00"), cogs);
    assertEquals(0, older.getQtyRemaining());
    assertEquals(4, newer.getQtyRemaining());
  }

  @Test
  void consumeAutoOpeningWhenShort() {
    StockPurchase opening = new StockPurchase();
    opening.setProductId(10L);
    opening.setQty(2);
    opening.setQtyRemaining(2);
    opening.setUnitCost(new BigDecimal("50.00"));
    opening.setSource(StockPurchaseSource.OPENING);

    when(purchases.findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(10L, 0))
        .thenReturn(new ArrayList<>())
        .thenReturn(new ArrayList<>(List.of(opening)));
    when(products.findById(10L)).thenReturn(Optional.of(product));
    when(purchases.save(any())).thenAnswer(inv -> inv.getArgument(0));

    ArgumentCaptor<StockPurchase> captor = ArgumentCaptor.forClass(StockPurchase.class);
    BigDecimal cogs = service.consume(10L, 2);
    verify(purchases).save(captor.capture());
    assertEquals(StockPurchaseSource.OPENING, captor.getValue().getSource());
    assertEquals(new BigDecimal("100.00"), cogs);
  }

  @Test
  void consumeNotFoundProduct() {
    when(purchases.findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(eq(10L), eq(0)))
        .thenReturn(new ArrayList<>());
    when(products.findById(10L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.consume(10L, 1));
  }

  private static StockPurchase layer(int qty, BigDecimal unit) {
    StockPurchase sp = new StockPurchase();
    sp.setProductId(10L);
    sp.setQty(qty);
    sp.setQtyRemaining(qty);
    sp.setUnitCost(unit);
    return sp;
  }
}