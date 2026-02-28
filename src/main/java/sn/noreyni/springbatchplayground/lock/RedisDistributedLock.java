package sn.noreyni.springbatchplayground.lock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.config.MsisdnGenerationProperties;

import java.time.Duration;

/**
 * Distributed lock using Redis SETNX with TTL.
 * Key format: msisdn-range-lock:{start}:{end}
 */
@Component
public class RedisDistributedLock {

    private static final Logger log = LoggerFactory.getLogger(RedisDistributedLock.class);
    private static final String LOCK_PREFIX = "msisdn-range-lock:";

    private final ReactiveStringRedisTemplate redisTemplate;
    private final Duration lockTtl;

    public RedisDistributedLock(ReactiveStringRedisTemplate redisTemplate,
                                MsisdnGenerationProperties properties) {
        this.redisTemplate = redisTemplate;
        this.lockTtl = Duration.ofSeconds(properties.lockTtlSeconds());
    }

    /**
     * Try to acquire a distributed lock.
     * @return Mono<Boolean> - true if lock acquired, false if already locked.
     */
    public Mono<Boolean> tryLock(long start, long end) {
        String key = LOCK_PREFIX + start + ":" + end;
        return redisTemplate.opsForValue()
                .setIfAbsent(key, "locked", lockTtl)
                .doOnNext(acquired -> {
                    if (Boolean.TRUE.equals(acquired)) {
                        log.info("Lock acquired for range [{} - {}]", start, end);
                    } else {
                        log.warn("Lock already held for range [{} - {}]", start, end);
                    }
                });
    }

    /**
     * Release the distributed lock.
     */
    public Mono<Boolean> unlock(long start, long end) {
        String key = LOCK_PREFIX + start + ":" + end;
        return redisTemplate.delete(key)
                .map(count -> count > 0)
                .doOnNext(released -> log.info("Lock released for range [{} - {}]: {}", start, end, released));
    }
}
