package com.hospital.hms.controller;


import com.hospital.hms.dto.PaymentDTO;
import com.hospital.hms.service.InvoiceService;
import com.hospital.hms.service.PaypalService;
import com.paypal.api.payments.Links;
import com.paypal.api.payments.Payment;
import com.paypal.base.rest.PayPalRESTException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@Slf4j
@RequestMapping("/api/paypal")
public class PaypalController {

    private final PaypalService paypalService;
    private final InvoiceService invoiceService;

    @GetMapping("/")
    public String home() {
        return "index";
    }

    //@PostMapping("/payment/create")
    public ResponseEntity<?> createPayment(
            @RequestParam("method") String method,
            @RequestParam("amount") String amount,
            @RequestParam("currency") String currency,
            @RequestParam("description") String description,
            @RequestParam("invoiceId") Long invoiceId
    ) {
        try {
            String cancelUrl = "http://localhost:8080/api/paypal/payment/cancel?invoiceId=" + invoiceId;
            String successUrl = "http://localhost:8080/api/paypal/payment/success?invoiceId=" + invoiceId;
            Payment payment = paypalService.createPayment(
                    Double.valueOf(amount), currency, method,
                    "sale", description, cancelUrl, successUrl
            );
            for (Links links : payment.getLinks()) {
                if (links.getRel().equals("approval_url")) {
                    return ResponseEntity.ok(Map.of("approvalUrl", links.getHref()));
                }
            }
        } catch (PayPalRESTException e) {
            log.error("Error occurred:: ", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "PayPal payment creation failed"));
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "No approval URL returned"));
    }

    @GetMapping("/payment/success")
    public ResponseEntity<?> paymentSuccess(
            @RequestParam("paymentId") String paymentId,
            @RequestParam("PayerID") String payerId,
            @RequestParam("invoiceId") Long invoiceId
    ) {
        try {
            Payment payment = paypalService.executePayment(paymentId, payerId);

            if (payment.getState().equals("approved")) {
                PaymentDTO dto = new PaymentDTO();
                dto.setPaymentMethod("PAYPAL");
                dto.setReferenceNumber(paymentId);
                dto.setAmount(Double.parseDouble(
                        payment.getTransactions().get(0).getAmount().getTotal()
                ));

                PaymentDTO recorded = invoiceService.recordPayment(invoiceId, dto);
                return ResponseEntity.ok(recorded);
            }

            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Payment not approved by PayPal"));

        } catch (PayPalRESTException e) {
            log.error("PayPal execution failed: ", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Payment execution failed"));
        }
    }

    @GetMapping("/payment/cancel")
    public ResponseEntity<?> paymentCancel(@RequestParam("invoiceId") Long invoiceId) {
        return ResponseEntity.ok(Map.of(
                "status", "CANCELLED",
                "invoiceId", invoiceId,
                "message", "Payment was cancelled by the user"
        ));
    }

    @GetMapping("/payment/error")
    public ResponseEntity<?> paymentError() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("status", "ERROR", "message", "An error occurred during payment"));
    }
}
