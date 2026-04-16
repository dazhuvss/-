package com.hmdp.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
public class CacheConfig {

    @Bean
    public Cache<String, Object> caffeineCache() {
        return Caffeine.newBuilder()
                // 初始缓存容量
                .initialCapacity(100)
                // 最大缓存容量
                .maximumSize(1000)
                // 缓存过期时间
                .expireAfterWrite(10, TimeUnit.MINUTES)
                // 记录缓存命中率
                .recordStats()
                .build();
    }
}
