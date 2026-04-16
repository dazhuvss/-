package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.CACHE_NULL_TTL;
import static com.hmdp.utils.RedisConstants.LOCK_SHOP_KEY;

@Slf4j
@Component
public class CacheClient {

    private final StringRedisTemplate stringRedisTemplate;
    private final Cache<String, Object> caffeineCache;
    
    // 从配置文件读取Caffeine缓存开关
    @Value("${caffeine.enabled:false}")
    private boolean enableCaffeineCache;

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    public CacheClient(StringRedisTemplate stringRedisTemplate, Cache<String, Object> caffeineCache) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.caffeineCache = caffeineCache;
    }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        // 设置Caffeine缓存
        if (enableCaffeineCache) {
            caffeineCache.put(key, value);
        }
        // 设置Redis缓存
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        // 设置逻辑过期
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
        // 设置Caffeine缓存
        if (enableCaffeineCache) {
            caffeineCache.put(key, redisData);
        }
        // 写入Redis
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    public <R,ID> R queryWithPassThrough(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit){
        String key = keyPrefix + id;
        // 1.从Caffeine缓存查询
        if (enableCaffeineCache) {
            Object cachedValue = caffeineCache.getIfPresent(key);
            if (cachedValue != null) {
                // 2.存在，直接返回
                if (cachedValue instanceof String && ((String) cachedValue).isEmpty()) {
                    // 空值缓存
                    return null;
                }
                if (cachedValue instanceof String) {
                    return JSONUtil.toBean((String) cachedValue, type);
                }
                return (R) cachedValue;
            }
        }
        
        // 3.从redis查询商铺缓存
        String json = stringRedisTemplate.opsForValue().get(key);
        // 4.判断是否存在
        if (StrUtil.isNotBlank(json)) {
            // 5.存在，更新Caffeine缓存并返回
            R r = JSONUtil.toBean(json, type);
            if (enableCaffeineCache) {
                caffeineCache.put(key, r);
            }
            return r;
        }
        // 判断命中的是否是空值
        if (json != null) {
            // 将空值写入Caffeine缓存
            if (enableCaffeineCache) {
                caffeineCache.put(key, "");
            }
            // 返回一个错误信息
            return null;
        }

        // 6.不存在，根据id查询数据库
        R r = dbFallback.apply(id);
        // 7.不存在，返回错误
        if (r == null) {
            // 将空值写入Caffeine和redis
            if (enableCaffeineCache) {
                caffeineCache.put(key, "");
            }
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            // 返回错误信息
            return null;
        }
        // 8.存在，写入缓存
        this.set(key, r, time, unit);
        return r;
    }

    public <R, ID> R queryWithLogicalExpire(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        // 1.从Caffeine缓存查询
        if (enableCaffeineCache) {
            Object cachedValue = caffeineCache.getIfPresent(key);
            if (cachedValue != null) {
                // 2.存在，检查是否过期
                if (cachedValue instanceof RedisData) {
                    RedisData redisData = (RedisData) cachedValue;
                    R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
                    LocalDateTime expireTime = redisData.getExpireTime();
                    if(expireTime.isAfter(LocalDateTime.now())) {
                        // 2.1.未过期，直接返回
                        return r;
                    }
                }
            }
        }
        
        // 3.从redis查询商铺缓存
        String json = stringRedisTemplate.opsForValue().get(key);
        // 4.判断是否存在
        if (StrUtil.isBlank(json)) {
            // 5.不存在，直接返回
            return null;
        }
        // 6.命中，需要先把json反序列化为对象
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
        LocalDateTime expireTime = redisData.getExpireTime();
        // 7.判断是否过期
        if(expireTime.isAfter(LocalDateTime.now())) {
            // 7.1.未过期，更新Caffeine缓存并返回
            if (enableCaffeineCache) {
                caffeineCache.put(key, redisData);
            }
            return r;
        }
        // 7.2.已过期，需要缓存重建
        // 8.缓存重建
        // 8.1.获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lockKey);
        // 8.2.判断是否获取锁成功
        if (isLock){
            // 8.3.成功，开启独立线程，实现缓存重建
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    // 查询数据库
                    R newR = dbFallback.apply(id);
                    // 重建缓存
                    this.setWithLogicalExpire(key, newR, time, unit);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }finally {
                    // 释放锁
                    unlock(lockKey);
                }
            });
        }
        // 8.4.返回过期的商铺信息
        return r;
    }

    public <R, ID> R queryWithMutex(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        // 1.从Caffeine缓存查询
        if (enableCaffeineCache) {
            Object cachedValue = caffeineCache.getIfPresent(key);
            if (cachedValue != null) {
                // 2.存在，直接返回
                if (cachedValue instanceof String && ((String) cachedValue).isEmpty()) {
                    // 空值缓存
                    return null;
                }
                if (cachedValue instanceof String) {
                    return JSONUtil.toBean((String) cachedValue, type);
                }
                return (R) cachedValue;
            }
        }
        
        // 3.从redis查询商铺缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        // 4.判断是否存在
        if (StrUtil.isNotBlank(shopJson)) {
            // 5.存在，更新Caffeine缓存并返回
            R r = JSONUtil.toBean(shopJson, type);
            if (enableCaffeineCache) {
                caffeineCache.put(key, r);
            }
            return r;
        }
        // 判断命中的是否是空值
        if (shopJson != null) {
            // 将空值写入Caffeine缓存
            if (enableCaffeineCache) {
                caffeineCache.put(key, "");
            }
            // 返回一个错误信息
            return null;
        }

        // 6.实现缓存重建
        // 6.1.获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            // 6.2.判断是否获取成功
            if (!isLock) {
                // 6.3.获取锁失败，休眠并重试
                Thread.sleep(50);
                return queryWithMutex(keyPrefix, id, type, dbFallback, time, unit);
            }
            // 6.4.获取锁成功，根据id查询数据库
            r = dbFallback.apply(id);
            // 7.不存在，返回错误
            if (r == null) {
                // 将空值写入Caffeine和redis
                if (enableCaffeineCache) {
                    caffeineCache.put(key, "");
                }
                stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                // 返回错误信息
                return null;
            }
            // 8.存在，写入缓存
            this.set(key, r, time, unit);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }finally {
            // 9.释放锁
            unlock(lockKey);
        }
        // 10.返回
        return r;
    }

    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unlock(String key) {
        stringRedisTemplate.delete(key);
    }
}
