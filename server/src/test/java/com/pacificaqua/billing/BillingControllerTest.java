package com.pacificaqua.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.billing.BillingDtos.BillPreview;
import com.pacificaqua.billing.BillingDtos.CustomerLedger;
import com.pacificaqua.billing.BillingDtos.GenerateBillRequest;
import com.pacificaqua.billing.BillingDtos.InvoiceSummary;
import com.pacificaqua.customer.CustomerDtos.CustomerResponse;
import com.pacificaqua.customer.CustomerService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BillingControllerTest {

  @Mock BillingService billingService;
  @Mock CustomerService customerService;
  @InjectMocks BillingController controller;

  @Test
  void searchDelegatesToCustomerService() {
    List<CustomerResponse> list = List.of();
    when(customerService.list("acme", null)).thenReturn(list);
    assertEquals(list, controller.search("acme"));
  }

  @Test
  void ledgerAndInvoicesDelegate() {
    CustomerLedger ledger = mock(CustomerLedger.class);
    List<InvoiceSummary> invoices = List.of();
    BillPreview preview = mock(BillPreview.class);
    when(billingService.ledger(3L, List.of(2025), List.of(6))).thenReturn(ledger);
    when(billingService.listInvoices(3L)).thenReturn(invoices);
    when(billingService.getInvoice(99L)).thenReturn(preview);

    assertEquals(ledger, controller.ledger(3L, List.of(2025), List.of(6)));
    assertEquals(invoices, controller.listInvoices(3L));
    assertEquals(preview, controller.getInvoice(99L));
  }

  @Test
  void billActionsDelegate() {
    GenerateBillRequest req = mock(GenerateBillRequest.class);
    BillPreview preview = mock(BillPreview.class);
    when(billingService.preview(req)).thenReturn(preview);
    when(billingService.persistBill(req)).thenReturn(preview);
    when(billingService.previousBill(req)).thenReturn(preview);
    when(billingService.generate(req)).thenReturn(preview);

    assertEquals(preview, controller.preview(req));
    assertEquals(preview, controller.persistBill(req));
    assertEquals(preview, controller.previousBill(req));
    assertEquals(preview, controller.generate(req));
    verify(billingService).generate(req);
  }
}