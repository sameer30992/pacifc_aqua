package com.pacificaqua.repo;

import com.pacificaqua.domain.Payment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
  List<Payment> findByVisitIdOrderByPaidAtAsc(Long visitId);

  void deleteByVisitId(Long visitId);
}
