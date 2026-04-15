package com.lin.user.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

@RestController
@RequestMapping("/user")
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);
    private final Random random = new Random();

    @GetMapping("/{id}")
    public Map<String, Object> getUserInfo(@PathVariable("id") Long id) throws InterruptedException {
        log.info("Received request to fetch user info for ID: {}", id);
        
        // 模拟 100~500ms 的处理延迟，用于在 SkyWalking 拓扑图观察耗时
        int delay = 100 + random.nextInt(400);
        Thread.sleep(delay);
        
        // 模拟偶发性异常 (20% 概率)
        if (id == 999 || random.nextInt(100) < 20) {
            log.error("Failed to query user DB for ID {}", id);
            throw new RuntimeException("Database error in User Service");
        }

        Map<String, Object> user = new HashMap<>();
        user.put("id", id.toString()); // 根据规则，全局 ID 用 String 防止精度丢失
        user.put("name", "User_" + id);
        user.put("level", delay > 300 ? "VIP" : "Normal");
        
        log.info("Successfully fetched user info, delay: {}ms", delay);
        return user;
    }
}
