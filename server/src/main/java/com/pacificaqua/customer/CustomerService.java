package com.pacificaqua.customer;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.common.PageResponse;
import com.pacificaqua.common.TextSanitizer;
import com.pacificaqua.customer.CustomerDtos.CustomerRequest;
import com.pacificaqua.customer.CustomerDtos.CustomerResponse;
import com.pacificaqua.customer.CustomerDtos.CustomerSyncMeta;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.enums.EntityStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.VisitRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {
  private static final long SYNC_META_CACHE_TTL_MS = 3_000L;
  private static final long FULL_LIST_CACHE_TTL_MS = 10_000L;

  private final CustomerRepository customers;
  private final VisitRepository visits;
  private final AvatarStorageService avatars;

  private final Object syncMetaLock = new Object();
  private volatile CustomerSyncMeta cachedSyncMeta;
  private volatile long cachedSyncMetaAtMs;

  private final Object fullListLock = new Object();
  private volatile List<CustomerResponse> cachedFullList;
  private volatile long cachedFullListAtMs;

  public CustomerService(
      CustomerRepository customers, VisitRepository visits, AvatarStorageService avatars) {
    this.customers = customers;
    this.visits = visits;
    this.avatars = avatars;
  }

  @Transactional(readOnly = true)
  public CustomerSyncMeta syncMeta() {
    long now = System.currentTimeMillis();
    CustomerSyncMeta hit = cachedSyncMeta;
    if (hit != null && now - cachedSyncMetaAtMs < SYNC_META_CACHE_TTL_MS) {
      return hit;
    }
    synchronized (syncMetaLock) {
      now = System.currentTimeMillis();
      hit = cachedSyncMeta;
      if (hit != null && now - cachedSyncMetaAtMs < SYNC_META_CACHE_TTL_MS) {
        return hit;
      }
      CustomerSyncMeta built = loadSyncMeta();
      cachedSyncMeta = built;
      cachedSyncMetaAtMs = now;
      return built;
    }
  }

  private CustomerSyncMeta loadSyncMeta() {
    List<Object[]> rows = customers.syncMetaRow();
    if (rows != null && !rows.isEmpty() && rows.get(0) != null) {
      Object[] row = rows.get(0);
      Instant customersRevision = toInstant(row[0]);
      Instant balancesRevision = toInstant(row[1]);
      long activeCount = row[2] == null ? 0L : ((Number) row[2]).longValue();
      return new CustomerSyncMeta(
          customersRevision != null ? customersRevision : Instant.EPOCH,
          balancesRevision != null ? balancesRevision : Instant.EPOCH,
          activeCount);
    }
    Instant customersRevision = customers.maxActiveUpdatedAt();
    Instant balancesRevision = visits.maxActiveUpdatedAt();
    return new CustomerSyncMeta(
        customersRevision != null ? customersRevision : Instant.EPOCH,
        balancesRevision != null ? balancesRevision : Instant.EPOCH,
        customers.countActive());
  }

  @Transactional(readOnly = true)
  public List<CustomerResponse> list(String q, String balanceFilter) {
    boolean fullCatalog = blank(q) == null && isAllBalance(balanceFilter);
    if (fullCatalog) {
      long now = System.currentTimeMillis();
      List<CustomerResponse> hit = cachedFullList;
      if (hit != null && now - cachedFullListAtMs < FULL_LIST_CACHE_TTL_MS) {
        return hit;
      }
      synchronized (fullListLock) {
        now = System.currentTimeMillis();
        hit = cachedFullList;
        if (hit != null && now - cachedFullListAtMs < FULL_LIST_CACHE_TTL_MS) {
          return hit;
        }
        List<CustomerResponse> built = buildList(null, null);
        cachedFullList = built;
        cachedFullListAtMs = now;
        return built;
      }
    }
    return buildList(blank(q), blank(balanceFilter));
  }

  private List<CustomerResponse> buildList(String q, String balanceFilter) {
    List<Customer> list = customers.searchActive(q);
    // Full-list / autosuggest path: one GROUP BY for all dues (avoid huge IN lists).
    Map<Long, BigDecimal> dueByCustomer = sumDueForList(list, q == null);
    return list.stream()
        .map(c -> toListDto(c, dueByCustomer.getOrDefault(c.getId(), BigDecimal.ZERO)))
        .filter(c -> {
          if (balanceFilter == null || balanceFilter.isBlank() || "all".equalsIgnoreCase(balanceFilter)) return true;
          if ("with".equalsIgnoreCase(balanceFilter)) return c.outstanding().compareTo(BigDecimal.ZERO) > 0;
          if ("none".equalsIgnoreCase(balanceFilter)) return c.outstanding().compareTo(BigDecimal.ZERO) <= 0;
          return true;
        })
        .toList();
  }

  private void bustListCaches() {
    cachedFullList = null;
    cachedFullListAtMs = 0L;
    cachedSyncMeta = null;
    cachedSyncMetaAtMs = 0L;
  }

  @Transactional(readOnly = true)
  public PageResponse<CustomerResponse> listPage(
      String q, String balanceFilter, int page, int size, String sortBy, String sortDir) {
    String bal = blank(balanceFilter);
    String query = blank(q);
    int pageNo = Math.max(page, 0);
    int pageSize = Math.min(Math.max(size, 1), 100);
    boolean outstanding = sortBy != null && sortBy.equalsIgnoreCase("outstanding");
    boolean desc = sortDir != null && sortDir.equalsIgnoreCase("desc");
    Sort.Direction direction = desc ? Sort.Direction.DESC : Sort.Direction.ASC;

    Page<Customer> result;
    if (outstanding) {
      PageRequest pr = PageRequest.of(pageNo, pageSize);
      result = desc
          ? customers.searchActivePagedOutstandingDesc(query, bal, pr)
          : customers.searchActivePagedOutstandingAsc(query, bal, pr);
    } else {
      Sort sort = "createdAt".equalsIgnoreCase(sortBy)
          ? Sort.by(direction, "createdAt").and(Sort.by(Sort.Direction.ASC, "name"))
          : Sort.by(direction, "name");
      result = customers.searchActivePaged(query, bal, PageRequest.of(pageNo, pageSize, sort));
    }

    Map<Long, BigDecimal> dueByCustomer = sumDueByCustomer(result.getContent());
    Page<CustomerResponse> mapped = result.map(
        c -> toListDto(c, dueByCustomer.getOrDefault(c.getId(), BigDecimal.ZERO)));
    return PageResponse.from(mapped);
  }

  @Transactional(readOnly = true)
  public CustomerResponse get(Long id) {
    Customer c = customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer not found"));
    return toDto(c, visits.sumBalanceByCustomer(c.getId()));
  }

  @Transactional
  public CustomerResponse create(CustomerRequest req) {
    Customer c = new Customer();
    apply(c, req);
    c.setStatus(EntityStatus.ACTIVE);
    Customer saved = customers.save(c);
    bustListCaches();
    return toDto(saved, BigDecimal.ZERO);
  }

  @Transactional
  public CustomerResponse update(Long id, CustomerRequest req) {
    Customer c = customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer not found"));
    apply(c, req);
    Customer saved = customers.save(c);
    bustListCaches();
    return toDto(saved, visits.sumBalanceByCustomer(saved.getId()));
  }

  @Transactional
  public void remove(Long id) {
    Customer c = customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer not found"));
    c.setStatus(EntityStatus.INACTIVE);
    customers.save(c);
    bustListCaches();
  }

  private void apply(Customer c, CustomerRequest req) {
    c.setName(TextSanitizer.cleanRequired(req.name(), "Name"));
    c.setPhone(blank(req.phone()));
    c.setCityArea(TextSanitizer.clean(blank(req.cityArea())));
    c.setType(req.type());
    c.setCardNo(TextSanitizer.clean(blank(req.cardNo())));
    c.setNotes(TextSanitizer.clean(blank(req.notes())));
    c.setRouteHelperId(req.routeHelperId());
    String previous = c.getAvatarPath();
    c.setAvatarPath(avatars.persist(req.avatarPath(), previous));
  }

  private CustomerResponse toDto(Customer c, BigDecimal outstanding) {
    return new CustomerResponse(
        c.getId(), c.getName(), c.getPhone(), c.getCityArea(), c.getType(), c.getCardNo(),
        c.getNotes(), c.getRouteHelperId(), c.getAvatarPath(), c.getStatus(), outstanding,
        c.getCreatedAt());
  }

  /** List/cache payloads omit notes (NON_NULL) to cut JSON size. */
  private CustomerResponse toListDto(Customer c, BigDecimal outstanding) {
    return new CustomerResponse(
        c.getId(), c.getName(), c.getPhone(), c.getCityArea(), c.getType(), c.getCardNo(),
        null, c.getRouteHelperId(), c.getAvatarPath(), c.getStatus(), outstanding,
        c.getCreatedAt());
  }

  private Map<Long, BigDecimal> sumDueForList(List<Customer> list, boolean fullCatalog) {
    if (list == null || list.isEmpty()) {
      return Map.of();
    }
    if (fullCatalog || list.size() > 80) {
      Map<Long, BigDecimal> dues = new HashMap<>();
      for (Object[] row : visits.sumAllActiveBalancesByCustomer()) {
        putDue(dues, row);
      }
      return dues;
    }
    return sumDueByCustomer(list);
  }

  private Map<Long, BigDecimal> sumDueByCustomer(List<Customer> list) {
    Map<Long, BigDecimal> dues = new HashMap<>();
    if (list == null || list.isEmpty()) {
      return dues;
    }
    List<Long> ids = list.stream().map(Customer::getId).collect(Collectors.toList());
    for (Object[] row : visits.sumBalanceGroupedByCustomer(ids)) {
      putDue(dues, row);
    }
    return dues;
  }

  private static void putDue(Map<Long, BigDecimal> dues, Object[] row) {
    Long customerId = ((Number) row[0]).longValue();
    BigDecimal balance = row[1] instanceof BigDecimal
        ? (BigDecimal) row[1]
        : new BigDecimal(row[1].toString());
    dues.put(customerId, balance);
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  private static boolean isAllBalance(String balanceFilter) {
    return balanceFilter == null || balanceFilter.isBlank() || "all".equalsIgnoreCase(balanceFilter);
  }

  private static Instant toInstant(Object value) {
    if (value == null) return null;
    if (value instanceof Instant i) return i;
    if (value instanceof java.sql.Timestamp ts) return ts.toInstant();
    if (value instanceof java.util.Date d) return d.toInstant();
    return Instant.parse(String.valueOf(value));
  }
}
