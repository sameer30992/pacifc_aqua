package com.pacificaqua.repo;

import com.pacificaqua.domain.Invoice;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
  List<Invoice> findByIdIn(Collection<Long> ids);

  List<Invoice> findByCustomerIdOrderByInvoiceAtDesc(Long customerId);

  @Query("""
      select distinct v.billedInvoiceId from Visit v
      where v.customerId = :customerId
        and v.status = com.pacificaqua.domain.enums.VisitStatus.ACTIVE
        and v.billedInvoiceId is not null
        and v.visitAt >= :from and v.visitAt < :to
      """)
  List<Long> findInvoiceIdsForCustomerBetween(
      @Param("customerId") Long customerId,
      @Param("from") java.time.Instant from,
      @Param("to") java.time.Instant to);
}
