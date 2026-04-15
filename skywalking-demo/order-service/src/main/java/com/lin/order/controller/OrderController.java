package com.lin.order.controller;

import org.apache.skywalking.apm.toolkit.trace.Tag;
import org.apache.skywalking.apm.toolkit.trace.Trace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/order")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final RestTemplate restTemplate;

    @Value("${user-service.url}")
    private String userServiceUrl;

    public OrderController(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @GetMapping("/create")
    public Map<String, Object> createOrder(@RequestParam("userId") Long userId) {
        log.info("Received order creation request for user: {}", userId);
        
        String orderId = UUID.randomUUID().toString().replace("-", "");
        
        // 模拟调用一些本地的重要方法，并使用 @Trace 来手动加入链路
        boolean stockChecked = checkStockLocally(orderId);
        
        log.info("Local stock check result: {}", stockChecked);

        // 发起 HTTP 调用获取用户信息
        // 此处的 HTTP 调用会被 SkyWalking 自动拦截，并将 TraceId 通过请求头传递给 User Service
        log.info("Calling internal user service: {}", userServiceUrl);
        Map userInfo = new HashMap<>();
        try {
            userInfo = restTemplate.getForObject(userServiceUrl + "/user/" + userId, Map.class);
        } catch (Exception e) {
            log.error("Internal call to user service failed!", e);
            throw new RuntimeException("Create order failed due to user service error");
        }

        Map<String, Object> result = new HashMap<>();
        result.put("orderId", orderId);
        result.put("status", "SUCCESS");
        result.put("userInfo", userInfo);
        
        log.info("Order created successfully: {}", orderId);
        return result;
    }

    // 这是一个本地方法，不是通过 Controller 进来的，默认可能不会作为特殊的 Span。
    // 使用 @Trace 注解，能使其在调用链路详情里体现为一个独立的方块。
    @Trace(operationName = "Custom-Stock-Check")
    @Tag(key = "biz.orderId", value = "arg[0]")
    public boolean checkStockLocally(String orderId) {
        log.info("Performing local stock check for order...");
        try {
            Thread.sleep(50); // 模拟耗时
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return true;
    }
}
