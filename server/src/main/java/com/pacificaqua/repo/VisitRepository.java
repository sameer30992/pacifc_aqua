package com.pacificaqua.repo;

import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.VisitStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VisitRepository extends JpaRepository<Visit, Long> {
  Optional<Visit> findByClientRequestId(String clientRequestId);

  @Query("""
      select v from Visit v
      where v.visitAt >= :from and v.visitAt < :to
        and (:status is null or v.paymentStatus = :status)
        and (:helperId is null or v.helperId = :helperId)
        and (:tripId is null or v.plantTripId = :tripId)
        and (:productId is null or exists (
              select 1 from VisitLine vl
              where vl.visit = v and vl.productId = :productId))
        and (:q is null or :q = '' or lower(v.visitNo) like lower(concat('%', :q, '%'))
              or (v.plantTripId is not null and concat('', v.plantTripId) = :q)
              or exists (
              select 1 from Customer c where c.id = v.customerId and (
                lower(c.name) like lower(concat('%', :q, '%'))
                or c.phone like concat('%', :q, '%')
                or lower(coalesce(c.cityArea, '')) like lower(concat('%', :q, '%'))
              ))
              or exists (select 1 from User u where u.id = v.helperId and lower(u.name) like lower(concat('%', :q, '%'))))
        and (:area is null or :area = '' or exists (
              select 1 from Customer c2 where c2.id = v.customerId
                and lower(coalesce(c2.cityArea, '')) like lower(concat('%', :area, '%'))))
      order by v.visitAt desc
      """)
  Page<Visit> search(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("q") String q,
      @Param("status") PaymentStatus status,
      @Param("area") String area,
      @Param("helperId") Long helperId,
      @Param("tripId") Long tripId,
      @Param("productId") Long productId,
      Pageable pageable);

  /** Fast path when text/area/product filters are absent (desk default). */
  @Query("""
      select v from Visit v
      where v.visitAt >= :from and v.visitAt < :to
        and (:status is null or v.paymentStatus = :status)
        and (:helperId is null or v.helperId = :helperId)
        and (:tripId is null or v.plantTripId = :tripId)
      order by v.visitAt desc
      """)
  Page<Visit> searchSimple(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("status") PaymentStatus status,
      @Param("helperId") Long helperId,
      @Param("tripId") Long tripId,
      Pageable pageable);

  @Query("""
      select distinct v from Visit v
      left join fetch v.lines
      where v.id in :ids
      """)
  List<Visit> findWithLinesByIdIn(@Param("ids") Collection<Long> ids);

  List<Visit> findByCustomerIdAndStatusAndVisitAtGreaterThanEqualAndVisitAtLessThanOrderByVisitAtAsc(
      Long customerId, VisitStatus status, Instant from, Instant to);

  List<Visit> findByCustomerIdAndStatusOrderByVisitAtAsc(Long customerId, VisitStatus status);

  @Query("""
      select distinct v.customerId from Visit v
      where v.rollingId = :rollingId
        and v.visitAt >= :from and v.visitAt < :to
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      """)
  List<Long> findVisitedCustomerIdsForRolling(
      @Param("rollingId") Long rollingId, @Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select v.rollingId, v.customerId from Visit v
      where v.rollingId in :rollingIds
        and v.visitAt >= :from and v.visitAt < :to
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      """)
  List<Object[]> findVisitedCustomerIdsForRollings(
      @Param("rollingIds") Collection<Long> rollingIds,
      @Param("from") Instant from,
      @Param("to") Instant to);

  @Query("""
      select v from Visit v
      where v.customerId = :customerId
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.balance > 0
      order by v.visitAt asc
      """)
  List<Visit> findDueByCustomerId(@Param("customerId") Long customerId);

  @Query("""
      select coalesce(sum(v.balance), 0) from Visit v
      where v.customerId = :customerId and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      """)
  BigDecimal sumBalanceByCustomer(@Param("customerId") Long customerId);

  @Query("""
      select coalesce(sum(v.balance), 0) from Visit v
      where v.customerId = :customerId
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt < :before
      """)
  BigDecimal sumBalanceByCustomerBefore(
      @Param("customerId") Long customerId, @Param("before") Instant before);

  @Query("""
      select max(v.updatedAt)
      from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      """)
  Instant maxActiveUpdatedAt();

  @Query("""
      select v.customerId, coalesce(sum(v.balance), 0)
      from Visit v
      where v.customerId in :customerIds
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      group by v.customerId
      """)
  List<Object[]> sumBalanceGroupedByCustomer(@Param("customerIds") Collection<Long> customerIds);

  /** Full outstanding map — prefer over large IN-lists when hydrating every customer. */
  @Query("""
      select v.customerId, coalesce(sum(v.balance), 0)
      from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.balance <> 0
      group by v.customerId
      """)
  List<Object[]> sumAllActiveBalancesByCustomer();

  @Query("""
      select coalesce(sum(v.amountTotal), 0) from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt >= :from and v.visitAt < :to
      """)
  BigDecimal sumRevenue(@Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select coalesce(sum(v.amountPaid), 0) from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt >= :from and v.visitAt < :to
      """)
  BigDecimal sumCollected(@Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select coalesce(sum(v.balance), 0) from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.balance <> 0
      """)
  BigDecimal sumAllPending();

  /**
   * Single-scan dashboard KPIs: [revenue, collected, pendingAll, visitCountInWindow].
   * Pending is all-time outstanding; revenue/collected/count are windowed.
   */
  @Query(
      value =
          """
          select
            coalesce(sum(case when visit_at >= :from and visit_at < :to then amount_total else 0 end), 0),
            coalesce(sum(case when visit_at >= :from and visit_at < :to then amount_paid else 0 end), 0),
            coalesce(sum(case when balance <> 0 then balance else 0 end), 0),
            coalesce(sum(case when visit_at >= :from and visit_at < :to then 1 else 0 end), 0)
          from visits
          where status = 'ACTIVE'
          """,
      nativeQuery = true)
  List<Object[]> dashboardKpis(@Param("from") Instant from, @Param("to") Instant to);

  long countByStatusAndVisitAtGreaterThanEqualAndVisitAtLessThan(VisitStatus status, Instant from, Instant to);

  List<Visit> findTop8ByStatusOrderByVisitAtDesc(VisitStatus status);

  /**
   * Recent sales with customer/helper names in one round-trip.
   * Columns: visitId, visitNo, customerId, customerName, customerAvatar,
   * helperId, helperName, helperAvatar, amountTotal, paymentStatus
   */
  @Query(
      value =
          """
          select v.id, v.visit_no, v.customer_id, c.name, c.avatar_path,
                 v.helper_id, u.name, u.avatar_path, v.amount_total, v.payment_status
          from visits v
          left join customers c on c.id = v.customer_id
          left join users u on u.id = v.helper_id
          where v.status = 'ACTIVE'
          order by v.visit_at desc
          limit 8
          """,
      nativeQuery = true)
  List<Object[]> findRecentSalesEnriched();

  @Query(
      value =
          """
          select date(visit_at) as d, coalesce(sum(amount_total), 0)
          from visits
          where status = 'ACTIVE' and visit_at >= :from and visit_at < :to
          group by date(visit_at)
          """,
      nativeQuery = true)
  List<Object[]> sumRevenueByDay(@Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select v.paymentStatus, coalesce(sum(v.amountTotal), 0)
      from Visit v
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt >= :from and v.visitAt < :to
      group by v.paymentStatus
      """)
  List<Object[]> sumRevenueByPaymentStatus(@Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select vl.productNameSnap, coalesce(sum(vl.lineAmount), 0)
      from Visit v join v.lines vl
      where v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt >= :from and v.visitAt < :to
      group by vl.productNameSnap
      """)
  List<Object[]> sumRevenueByProduct(@Param("from") Instant from, @Param("to") Instant to);

  @Query("""
      select vl.productId, coalesce(sum(vl.qtyDiya), 0), coalesce(sum(vl.qtyMila), 0)
      from Visit v join v.lines vl
      where v.helperId = :helperId
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.visitAt >= :from
      group by vl.productId
      """)
  List<Object[]> sumGivenEmptyByProductSince(
      @Param("helperId") Long helperId,
      @Param("from") Instant from);

  @Query("""
      select vl.productId, coalesce(sum(vl.qtyDiya), 0), coalesce(sum(vl.qtyMila), 0)
      from Visit v join v.lines vl
      where v.rollingSessionId = :sessionId
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
      group by vl.productId
      """)
  List<Object[]> sumGivenEmptyByProductForRollingSession(@Param("sessionId") Long sessionId);
}
