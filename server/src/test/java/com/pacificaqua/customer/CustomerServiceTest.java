package com.pacificaqua.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.customer.CustomerDtos.CustomerRequest;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.enums.CustomerType;
import com.pacificaqua.domain.enums.EntityStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.VisitRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerServiceTest {

  @Mock CustomerRepository customers;
  @Mock VisitRepository visits;
  @Mock AvatarStorageService avatars;

  @InjectMocks CustomerService service;

  @Test
  void syncMetaUsesEpochWhenNull() {
    when(customers.syncMetaRow()).thenReturn(List.of());
    when(customers.maxActiveUpdatedAt()).thenReturn(null);
    when(visits.maxActiveUpdatedAt()).thenReturn(null);
    when(customers.countActive()).thenReturn(3L);
    var meta = service.syncMeta();
    assertEquals(Instant.EPOCH, meta.customersRevision());
    assertEquals(3L, meta.activeCount());
  }

  @Test
  void syncMetaUsesNativeRowAndCache() {
    Instant cust = Instant.parse("2026-01-01T00:00:00Z");
    Instant bal = Instant.parse("2026-01-02T00:00:00Z");
    when(customers.syncMetaRow())
        .thenReturn(List.<Object[]>of(new Object[] {cust, bal, 9L}));
    var meta = service.syncMeta();
    assertEquals(cust, meta.customersRevision());
    assertEquals(bal, meta.balancesRevision());
    assertEquals(9L, meta.activeCount());
    // Second call hits in-memory cache (no extra repo traffic required).
    assertEquals(meta, service.syncMeta());
  }

  @Test
  void listFiltersOutstandingBalance() {
    Customer c = customer(1L, "A");
    Customer c2 = customer(2L, "B");
    when(customers.searchActive(null)).thenReturn(List.of(c, c2));
    // Full catalog uses sumAllActiveBalancesByCustomer (skips zero balances).
    when(visits.sumAllActiveBalancesByCustomer())
        .thenReturn(List.<Object[]>of(new Object[] {1L, BigDecimal.TEN}));

    assertEquals(1, service.list(null, "with").size());
    assertEquals(1, service.list(null, "none").size());
    assertEquals(2, service.list(null, "all").size());
  }

  @Test
  void listPageOutstandingSort() {
    Customer c = customer(1L, "A");
    Page<Customer> page = new PageImpl<>(List.of(c));
    when(customers.searchActivePagedOutstandingDesc(eq(null), eq(null), any(Pageable.class)))
        .thenReturn(page);
    when(visits.sumBalanceGroupedByCustomer(anyList())).thenReturn(List.of());
    when(visits.sumBalanceByCustomer(1L)).thenReturn(BigDecimal.ZERO);

    var result = service.listPage(null, null, 0, 20, "outstanding", "desc");
    assertEquals(1, result.content().size());
  }

  @Test
  void getNotFound() {
    when(customers.findById(9L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.get(9L));
  }

  @Test
  void createAndUpdate() {
    when(avatars.persist(any(), any())).thenReturn(null);
    Customer saved = customer(5L, "New");
    when(customers.save(any(Customer.class))).thenAnswer(inv -> {
      Customer c = inv.getArgument(0);
      if (c.getId() == null) c.setId(5L);
      return c;
    });
    when(customers.findById(5L)).thenReturn(Optional.of(saved));
    when(visits.sumBalanceByCustomer(5L)).thenReturn(BigDecimal.ONE);

  var req =
        new CustomerRequest("Name", "99", "City", CustomerType.RETAIL, null, null, null, null);
    assertEquals(5L, service.create(req).id());
    assertEquals(BigDecimal.ONE, service.update(5L, req).outstanding());
  }

  @Test
  void removeSoftDeletes() {
    Customer c = customer(1L, "X");
    when(customers.findById(1L)).thenReturn(Optional.of(c));
    when(customers.save(c)).thenReturn(c);
    service.remove(1L);
    assertEquals(EntityStatus.INACTIVE, c.getStatus());
    verify(customers).save(c);
  }

  @Test
  void getSuccess() {
    Customer c = customer(1L, "A");
    when(customers.findById(1L)).thenReturn(Optional.of(c));
    when(visits.sumBalanceByCustomer(1L)).thenReturn(BigDecimal.TEN);
    assertEquals("A", service.get(1L).name());
    assertEquals(BigDecimal.TEN, service.get(1L).outstanding());
  }

  @Test
  void removeNotFound() {
    when(customers.findById(9L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.remove(9L));
  }

  private static Customer customer(Long id, String name) {
    Customer c = new Customer();
    c.setId(id);
    c.setName(name);
    c.setType(CustomerType.RETAIL);
    c.setStatus(EntityStatus.ACTIVE);
    return c;
  }
}