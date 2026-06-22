package com.hospital.hms.controller;

import com.hospital.hms.dto.PaymentDTO;
import com.hospital.hms.service.InvoiceService;
import com.hospital.hms.service.KashierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/kashier")
@RequiredArgsConstructor
public class KashierController {

    private final KashierService kashierService;
    private final InvoiceService invoiceService;

    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(
            @RequestBody Map<String, Object> body,
            @RequestHeader("x-kashier-signature") String signature
    ) {
        // the actual data is nested under "data" key
        Map<String, Object> data = (Map<String, Object>) body.get("data");

        // verify signature
        if (!kashierService.verifyWebhookSignature(data, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid signature"));
        }

        String status = data.get("status").toString();
        String event = body.get("event").toString();

        if ("pay".equals(event) && "SUCCESS".equals(status)) {
            // extract invoiceId from metaData
            Map<String, Object> metaData = (Map<String, Object>) data.get("metaData");
            Long invoiceId = Long.parseLong(metaData.get("invoiceId").toString());

            String transactionId = data.get("transactionId").toString();
            // amount comes as integer in their docs (e.g. 11334 = 113.34 EGP)
            Double amount = Double.parseDouble(data.get("amount").toString()) / 100;

            PaymentDTO dto = new PaymentDTO();
            dto.setPaymentMethod("INSTAPAY");
            dto.setReferenceNumber(transactionId);
            dto.setAmount(amount);

            invoiceService.recordPayment(invoiceId, dto);

            // respond immediately with 200 as docs say
            return ResponseEntity.ok().build();
        }

        return ResponseEntity.ok().build();
    }

    @GetMapping("/payment/success")
    public ResponseEntity<?> success(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(Map.of(
                "status", "SUCCESS",
                "message", "Payment completed, awaiting confirmation"
        ));
    }

    @GetMapping("/payment/failure")
    public ResponseEntity<?> failure() {
        return ResponseEntity.ok(Map.of("status", "FAILED"));
    }

}
