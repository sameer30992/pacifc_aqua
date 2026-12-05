package com.pacificaqua.repo;

import com.pacificaqua.domain.CustomerDailyLine;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerDailyLineRepository extends JpaRepository<CustomerDailyLine, Long> {

  List<CustomerDailyLine> findByCustomerIdOrderByIdAsc(Long customerId);

  void deleteByCustomerId(Long customerId);
}
