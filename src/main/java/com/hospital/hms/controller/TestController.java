package com.hospital.hms.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class TestController {

    @PostMapping("/webhook-test")
    public ResponseEntity<?> test(@RequestBody Map<String, Object> body) {
        System.out.println("Webhook test hit: " + body);
        return ResponseEntity.ok("received");
    }
}