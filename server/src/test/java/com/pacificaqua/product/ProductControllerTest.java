package com.pacificaqua.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.product.ProductDtos.ProductRequest;
import com.pacificaqua.product.ProductDtos.ProductResponse;
import com.pacificaqua.product.ProductDtos.PsSummaryResponse;
import com.pacificaqua.product.ProductDtos.PurchaseResponse;
import com.pacificaqua.product.ProductDtos.StockPatch;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductControllerTest {

  @Mock ProductService service;
  @InjectMocks ProductController controller;

  @Test
  void listAndReportsDelegate() {
    List<ProductResponse> products = List.of();
    List<PurchaseResponse> purchases = List.of();
    PsSummaryResponse summary = mock(PsSummaryResponse.class);
    when(service.list(true)).thenReturn(products);
    when(service.listPurchases("a", "b", 1L)).thenReturn(purchases);
    when(service.psSummary("a", "b", 1L)).thenReturn(summary);
    assertEquals(products, controller.list(true));
    assertEquals(purchases, controller.purchases("a", "b", 1L));
    assertEquals(summary, controller.psSummary("a", "b", 1L));
  }

  @Test
  void mutateEndpointsDelegate() {
    ProductRequest req = mock(ProductRequest.class);
    ProductResponse product = mock(ProductResponse.class);
    when(service.create(req)).thenReturn(product);
    when(service.update(3L, req)).thenReturn(product);
    when(service.setStock(3L, 10, null)).thenReturn(product);

    assertEquals(product, controller.create(req));
    assertEquals(product, controller.update(3L, req));
    assertEquals(product, controller.stock(3L, new StockPatch(10, null)));
    controller.delete(3L);
    verify(service).remove(3L);
  }
}