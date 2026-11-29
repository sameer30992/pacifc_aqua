package com.pacificaqua.product;

import com.pacificaqua.domain.Product;

/** Shared product business rules used across visit / plant flows. */
public final class ProductRules {
  private ProductRules() {}

  /**
   * Empty-back (mila) only for returnable jars. Bottles, pouches, and accessories
   * cannot be returned as empties.
   */
  public static boolean allowsEmptyReturn(Product product) {
    if (product == null) return false;
    String unit = norm(product.getUnit());
    if ("jar".equals(unit)) return true;
    if ("bottle".equals(unit) || "pouch".equals(unit) || "pcs".equals(unit) || "pc".equals(unit)) {
      return false;
    }
    String cat = norm(product.getCategory());
    String name = norm(product.getName());
    String blob = cat + " " + name;
    if (blob.contains("bottle")
        || blob.contains("pouch")
        || blob.contains("dispenser")
        || blob.contains(" ml")
        || blob.matches(".*\\bml\\b.*")) {
      return false;
    }
    return cat.contains("jar") || name.contains("jar") || name.contains("20 l") || name.contains("chill");
  }

  private static String norm(String s) {
    return s == null ? "" : s.trim().toLowerCase();
  }
}
