package com.hospital.hms.service;

import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public interface KashierService {
    String createPaymentUrl(Long invoiceId, Double amount, String currency);
    boolean verifyWebhookSignature(Map<String, Object> data, String receivedSignature);
}
