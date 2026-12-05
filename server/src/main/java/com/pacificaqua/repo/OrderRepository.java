package com.pacificaqua.repo;

import com.pacificaqua.domain.Order;
import com.pacificaqua.domain.enums.OrderStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

  @Query("""
      select distinct o from Order o
      left join fetch o.lines
      where (:status is null or o.status = :status)
        and (:helperId is null or o.helperId = :helperId)
        and (:customerId is null or o.customerId = :customerId)
        and (:unassigned = false or o.helperId is null)
        and (:from is null or o.scheduledAt >= :from)
        and (:to is null or o.scheduledAt < :to)
      order by o.scheduledAt asc, o.id asc
      """)
  List<Order> search(
      @Param("status") OrderStatus status,
      @Param("helperId") Long helperId,
      @Param("customerId") Long customerId,
      @Param("unassigned") boolean unassigned,
      @Param("from") Instant from,
      @Param("to") Instant to);

  @Query("""
      select distinct o from Order o
      left join fetch o.lines
      where o.helperId = :helperId
        and o.status in :statuses
      order by o.scheduledAt asc, o.id asc
      """)
  List<Order> findByHelperIdAndStatusInOrderByScheduledAtAsc(
      @Param("helperId") Long helperId,
      @Param("statuses") List<OrderStatus> statuses);

  @Query(
      value =
          """
          SELECT delivery_address, map_link
          FROM (
            SELECT
              delivery_address,
              map_link,
              MAX(CASE WHEN customer_id = :customerId THEN 1 ELSE 0 END) AS cust_rank,
              MAX(id) AS last_id
            FROM orders
            WHERE delivery_address IS NOT NULL
              AND delivery_address <> ''
              AND (:q = '' OR LOWER(delivery_address) LIKE LOWER(CONCAT('%', :q, '%')))
            GROUP BY delivery_address, map_link
          ) t
          ORDER BY cust_rank DESC, last_id DESC
          LIMIT 20
          """,
      nativeQuery = true)
  List<Object[]> suggestAddresses(
      @Param("q") String q, @Param("customerId") Long customerId);
}
