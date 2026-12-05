package com.pacificaqua.billing;

import com.pacificaqua.billing.BillingDtos.BillPreview;
import com.pacificaqua.billing.BillingDtos.CustomerLedger;
import com.pacificaqua.billing.BillingDtos.GenerateBillRequest;
import com.pacificaqua.billing.BillingDtos.InvoiceSummary;
import com.pacificaqua.customer.CustomerDtos.CustomerResponse;
import com.pacificaqua.customer.CustomerService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/billing")
@PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
public class BillingController {
  private final BillingService billingService;
  private final CustomerService customerService;

  public BillingController(BillingService billingService, CustomerService customerService) {
    this.billingService = billingService;
    this.customerService = customerService;
  }

  @GetMapping("/customers/search")
  public List<CustomerResponse> search(@RequestParam(required = false) String q) {
    return customerService.list(q, null);
  }

  @GetMapping("/customers/{id}/ledger")
  public CustomerLedger ledger(
      @PathVariable Long id,
      @RequestParam List<Integer> years,
      @RequestParam List<Integer> months) {
    return billingService.ledger(id, years, months);
  }

  @GetMapping("/customers/{id}/invoices")
  public List<InvoiceSummary> listInvoices(@PathVariable Long id) {
    return billingService.listInvoices(id);
  }

  @GetMapping("/invoices/{invoiceId}")
  public BillPreview getInvoice(@PathVariable Long invoiceId) {
    return billingService.getInvoice(invoiceId);
  }

  /** Draft preview — selected months only, unbilled P&S, no invoice number consumed. */
  @PostMapping("/preview")
  public BillPreview preview(@Valid @RequestBody GenerateBillRequest request) {
    return billingService.preview(request);
  }

  /** Persist invoice + mark included P&S entries billed. */
  @PostMapping("/persist")
  public BillPreview persistBill(@Valid @RequestBody GenerateBillRequest request) {
    return billingService.persistBill(request);
  }

  /** Re-open latest invoice for the selected months (print/download again). */
  @PostMapping("/previous")
  public BillPreview previousBill(@Valid @RequestBody GenerateBillRequest request) {
    return billingService.previousBill(request);
  }

  /** Backward-compatible: persist=true → persistBill, else preview. */
  @PostMapping("/generate")
  public BillPreview generate(@Valid @RequestBody GenerateBillRequest request) {
    return billingService.generate(request);
  }
}
