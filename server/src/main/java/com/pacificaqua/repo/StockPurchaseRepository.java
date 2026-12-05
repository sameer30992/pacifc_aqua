package com.pacificaqua.repo;

import com.pacificaqua.domain.StockPurchase;
import com.pacificaqua.domain.enums.StockPurchaseSource;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockPurchaseRepository extends JpaRepository<StockPurchase, Long> {

  List<StockPurchase> findByProductIdAndQtyRemainingGreaterThanOrderByPurchasedAtAscIdAsc(
      Long productId, int qtyRemainingGreaterThan);

  @Query(
      """
      SELECT sp FROM StockPurchase sp
      WHERE sp.source = :source
        AND sp.purchasedAt >= :from
        AND sp.purchasedAt < :to
        AND (:productId IS NULL OR sp.productId = :productId)
      ORDER BY sp.purchasedAt DESC, sp.id DESC
      """)
  List<StockPurchase> findPurchasesInRange(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("productId") Long productId,
      @Param("source") StockPurchaseSource source);

  @Query(
      """
      SELECT COALESCE(SUM(sp.qty), 0), COALESCE(SUM(sp.amountPaid), 0)
      FROM StockPurchase sp
      WHERE sp.source = :source
        AND sp.purchasedAt >= :from
        AND sp.purchasedAt < :to
        AND (:productId IS NULL OR sp.productId = :productId)
      """)
  Object[] sumPurchasesInRange(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("productId") Long productId,
      @Param("source") StockPurchaseSource source);
}
