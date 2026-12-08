package com.pacificaqua.product;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.domain.Product;
import org.junit.jupiter.api.Test;

class ProductRulesTest {

  @Test
  void nullProductDisallowsEmptyReturn() {
    assertFalse(ProductRules.allowsEmptyReturn(null));
  }

  @Test
  void jarUnitAllowsEmptyReturn() {
    Product p = product("20L Jar", "Water", "Jar");
    assertTrue(ProductRules.allowsEmptyReturn(p));
  }

  @Test
  void bottlePouchPcsDisallow() {
    assertFalse(ProductRules.allowsEmptyReturn(product("1L", "Water", "Bottle")));
    assertFalse(ProductRules.allowsEmptyReturn(product("Pouch", "Water", "Pouch")));
    assertFalse(ProductRules.allowsEmptyReturn(product("Cap", "Acc", "pcs")));
    assertFalse(ProductRules.allowsEmptyReturn(product("Cap", "Acc", "pc")));
  }

  @Test
  void nameOrCategoryHints() {
    assertFalse(ProductRules.allowsEmptyReturn(product("Dispenser Stand", "Accessories", "box")));
    assertFalse(ProductRules.allowsEmptyReturn(product("500 ml pack", "Retail", "box")));
    assertTrue(ProductRules.allowsEmptyReturn(product("Chill Jar", "Jars", "box")));
    assertTrue(ProductRules.allowsEmptyReturn(product("20 L refill", "Water", "box")));
  }

  private static Product product(String name, String category, String unit) {
    Product p = new Product();
    p.setName(name);
    p.setCategory(category);
    p.setUnit(unit);
    return p;
  }
}
