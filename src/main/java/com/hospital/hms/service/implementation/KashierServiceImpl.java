package com.hospital.hms.service.implementation;

import com.google.gson.Gson;
import com.hospital.hms.service.KashierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.codec.Hex;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class KashierServiceImpl implements KashierService {

    @Value("${kashier.api-key}")
    private String apiKey;

    @Value("${kashier.secret-key}")
    private String secretKey;

    @Value("${kashier.merchant-id}")
    private String merchantId;

    @Value("${kashier.mode}")
    private String mode;

    private final RestTemplate restTemplate;


    @Override
    public String createPaymentUrl(Long invoiceId, Double amount, String currency) {
        String url = mode.equals("test")
                ? "https://test-api.kashier.io/v3/payment/sessions"
                : "https://api.kashier.io/v3/payment/sessions";

        // set headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", secretKey);
        headers.set("api-key", apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        // expiry 1 hour from now
        String expireAt = java.time.Instant.now()
                .plusSeconds(3600)
                .toString();

        // build request body
        Map<String, Object> body = new HashMap<>();
        body.put("merchantId", merchantId);
        body.put("amount", String.format("%.2f", amount));
        body.put("currency", currency);
        body.put("order", invoiceId.toString());
        body.put("expireAt", expireAt);
        body.put("maxFailureAttempts", 3);
        body.put("type", "one-time");
        body.put("display", "en");
        body.put("allowedMethods", "card,wallet,instapay");
        body.put("merchantRedirect", "https://catalyst-spooky-projector.ngrok-free.dev/api/kashier/payment/success");
        body.put("serverWebhook", "https://catalyst-spooky-projector.ngrok-free.dev/webhook-test");

        Map<String, Object> customer = new HashMap<>();
        customer.put("email", "test@test.com");
        customer.put("reference", invoiceId.toString());
        body.put("customer", customer);

        Map<String, Object> metaData = new HashMap<>();
        metaData.put("invoiceId", invoiceId);
        body.put("failureRedirect", false);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                log.info("API Key being sent to Kashier: '{}'", apiKey);
                // sessionUrl is the redirect URL
                return response.getBody().get("sessionUrl").toString();
            }
        }  catch (HttpClientErrorException e) {
        log.error("Kashier error response: {}", e.getResponseBodyAsString());
        throw new RuntimeException("Kashier payment session creation failed: " + e.getResponseBodyAsString());
    } catch (Exception e) {
        log.error("Kashier session creation failed: ", e);
        throw new RuntimeException("Kashier payment session creation failed: " + e.getMessage());
    }

        throw new RuntimeException("No sessionUrl returned from Kashier");
    }

    @Override
    public boolean verifyWebhookSignature(Map<String, Object> data, String receivedSignature) {
        try {
            // 1. get signatureKeys from the data and sort them alphabetically
            List<String> signatureKeys = (List<String>) data.get("signatureKeys");
            Collections.sort(signatureKeys);

            // 2. build the payload string using those keys
            StringBuilder payload = new StringBuilder();
            for (int i = 0; i < signatureKeys.size(); i++) {
                String key = signatureKeys.get(i);
                /*String value = URLEncoder.encode(
                        data.get(key).toString(),
                        StandardCharsets.UTF_8
                ).replace("+", "%20");*/
                String value = data.get(key).toString();
                payload.append(key).append("=").append(value);
                if (i < signatureKeys.size() - 1) {
                    payload.append("&");
                }
            }


            log.info("Signature payload: {}", payload.toString());
            log.info("Received hash: {}", receivedSignature);
            log.info("API key used: {}", apiKey);

            // 3. hash it with your API key
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(
                    apiKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"
            );
            mac.init(secretKey);
            String computed = new String(
                    Hex.encode(mac.doFinal(payload.toString().getBytes(StandardCharsets.UTF_8)))
            );

            // ADD THIS LOG
            log.info("Computed hash: {}", computed);

            // 4. compare with what Kashier sent
            return computed.equals(receivedSignature);

        } catch (Exception e) {
            log.error("Signature verification failed: ", e);
            return false;
        }
    }

    private String generateHash(Long invoiceId, Double amount, String currency) {
        try {
            long amountInPiasters = Math.round(amount * 100);
            String data = merchantId + "." + invoiceId + "." + amountInPiasters + "." + currency;
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec key = new SecretKeySpec(secretKey.getBytes(), "HmacSHA256"); // ← secretKey here
            mac.init(key);
            byte[] hashBytes = mac.doFinal(data.getBytes());
            return new String(Hex.encode(hashBytes));
        } catch (Exception e) {
            throw new RuntimeException("Hash generation failed", e);
        }
    }

}
