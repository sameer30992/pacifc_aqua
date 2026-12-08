package com.pacificaqua.repo;

import com.pacificaqua.domain.CustomerDailyLine;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerDailyLineRepository extends JpaRepository<CustomerDailyLine, Long> {

  List<CustomerDailyLine> findByCustomerIdOrderByIdAsc(Long customerId);

  List<CustomerDailyLine> findByCustomerIdInOrderByIdAsc(Collection<Long> customerIds);

  void deleteByCustomerId(Long customerId);
}
