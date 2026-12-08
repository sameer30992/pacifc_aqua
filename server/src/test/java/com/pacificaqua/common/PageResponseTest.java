package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

  @Test
  void fromMapsSpringPage() {
    Page<String> page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 5), 12);
    PageResponse<String> res = PageResponse.from(page);
    assertEquals(List.of("a", "b"), res.content());
    assertEquals(1, res.page());
    assertEquals(5, res.size());
    assertEquals(12, res.totalElements());
    assertEquals(3, res.totalPages());
  }
}