package com.locallife.utils;

import java.util.concurrent.ThreadLocalRandom;

/*
 * @author DJChan
 * @date 2025/4/19
 */
public class RedisUtils {
    public static long getRandomTTL() {
        return getRandomTTL(1, 5);
    }

    public static long getRandomTTL(long min, long max) {
        if (min >= max) {
            throw new IllegalArgumentException("min must be less than max");
        }
        return ThreadLocalRandom.current().nextLong(min, max + 1);
    }

    public static long getTTLwithRandom(long ttl) {
        return getTTLwithRandom(ttl, 1, 5);
    }

    public static long getTTLwithRandom(long ttl, long min, long max) {
        if (min >= max) {
            throw new IllegalArgumentException("min must be less than max");
        }
        if (ttl <= 0) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        return ttl + ThreadLocalRandom.current().nextLong(min, max + 1);
    }
}
