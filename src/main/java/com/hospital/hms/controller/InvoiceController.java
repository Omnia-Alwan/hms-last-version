package com.hospital.hms.controller;

import com.hospital.hms.dto.InvoiceDTO;
import com.hospital.hms.dto.InvoiceItemDTO;
import com.hospital.hms.dto.PaymentDTO;
import com.hospital.hms.service.InvoiceService;
import com.hospital.hms.service.KashierService;
import com.hospital.hms.service.PaypalService;
import com.paypal.api.payments.Links;
import com.paypal.api.payments.Payment;
import com.paypal.base.rest.PayPalRESTException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/invoices")
@RequiredArgsConstructor
@Slf4j
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final PaypalService paypalService;
    private final KashierService kashierService;

    /** Accountant creates an invoice for a patient */
    @PostMapping
    public ResponseEntity<InvoiceDTO> create(@RequestBody Map<String, Object> body) {
        Long patientId    = Long.parseLong(body.get("patientId").toString());
        Long accountantId = body.get("accountantId") != null
                ? Long.parseLong(body.get("accountantId").toString()) : null;
        String notes = (String) body.get("notes");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.createInvoice(patientId, accountantId, notes));
    }
    //create a method that takes in paymentDto and then checks paymentMethod ?

    @GetMapping("/{id}")
    public ResponseEntity<InvoiceDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.getById(id));
    }

    @GetMapping("/number/{invoiceNumber}")
    public ResponseEntity<InvoiceDTO> getByNumber(@PathVariable String invoiceNumber) {
        return ResponseEntity.ok(invoiceService.getByInvoiceNumber(invoiceNumber));
    }

    @GetMapping
    public ResponseEntity<Page<InvoiceDTO>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(invoiceService.getAllInvoices(
                PageRequest.of(page, size, Sort.by("createdAt").descending())));
    }

    @GetMapping("/patient/{patientId}")
    public ResponseEntity<List<InvoiceDTO>> getByPatient(@PathVariable Long patientId) {
        return ResponseEntity.ok(invoiceService.getByPatient(patientId));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<InvoiceDTO>> getByStatus(@PathVariable String status) {
        return ResponseEntity.ok(invoiceService.getByStatus(status));
    }

    /** Add a line item to an invoice */
    @PostMapping("/{id}/items")
    public ResponseEntity<InvoiceDTO> addItem(
            @PathVariable Long id, @RequestBody InvoiceItemDTO itemDto) {
        return ResponseEntity.ok(invoiceService.addItem(id, itemDto));
    }

    /** Remove a line item */
    @DeleteMapping("/{id}/items/{itemId}")
    public ResponseEntity<InvoiceDTO> removeItem(
            @PathVariable Long id, @PathVariable Long itemId) {
        return ResponseEntity.ok(invoiceService.removeItem(id, itemId));
    }

   /* * Record a payment
    @PostMapping("/{id}/payments")
    public ResponseEntity<PaymentDTO> recordPayment(
            @PathVariable Long id, @RequestBody PaymentDTO paymentDto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.recordPayment(id, paymentDto));
    }*/
    @PostMapping("/{id}/payments")
    public ResponseEntity<?> pay(
            @PathVariable Long id, @RequestBody PaymentDTO paymentDto) {

        if ("PAYPAL".equals(paymentDto.getPaymentMethod())) {
            try {
                String cancelUrl  = "http://localhost:8080/api/paypal/payment/cancel?invoiceId=" + id;
                String successUrl = "http://localhost:8080/api/paypal/payment/success?invoiceId=" + id;

                Payment payment = paypalService.createPayment(
                        paymentDto.getAmount(),
                        "USD",
                        "paypal",
                        "sale",
                        "Invoice #" + id,
                        cancelUrl,
                        successUrl
                );

                for (Links links : payment.getLinks()) {
                    if (links.getRel().equals("approval_url")) {
                        return ResponseEntity.ok(Map.of("redirectUrl", links.getHref()));
                    }
                }

                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "No approval URL returned from PayPal"));

            } catch (PayPalRESTException e) {
                log.error("PayPal payment creation failed: ", e);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "PayPal payment creation failed"));
            }
        } else if ("INSTAPAY".equals(paymentDto.getPaymentMethod()) ||
            "KASHIER".equals(paymentDto.getPaymentMethod()) ||
             "CARD".equals(paymentDto.getPaymentMethod())) {
        String url = kashierService.createPaymentUrl(id, paymentDto.getAmount(), "EGP");
        return ResponseEntity.ok(Map.of("redirectUrl", url));
    }

        // CASH, INSURANCE — record immediately
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.recordPayment(id, paymentDto));
    }

    @GetMapping("/{id}/payments")
    public ResponseEntity<List<PaymentDTO>> getPayments(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.getPaymentsByInvoice(id));
    }

    @GetMapping("/patient/{patientId}/payments")
    public ResponseEntity<List<PaymentDTO>> getPaymentsByPatient(@PathVariable Long patientId) {
        return ResponseEntity.ok(invoiceService.getPaymentsByPatient(patientId));
    }

    @GetMapping("/payments/all")
    public ResponseEntity<List<PaymentDTO>> getAllPayments() {
        return ResponseEntity.ok(invoiceService.getAllPayments());
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<InvoiceDTO> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.cancelInvoice(id));
    }
}
