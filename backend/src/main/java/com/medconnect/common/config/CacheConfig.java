package com.medconnect.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    /** Autocomplete keeps working, only slower, when Redis is down. */
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    /** A cache holding List&lt;type&gt;; each module declares a bean for its own. */
    public static RedisCacheManagerBuilderCustomizer listCache(String name, Class<?> type, Duration ttl,
                                                               ObjectMapper mapper) {
        var javaType = mapper.getTypeFactory().constructCollectionType(List.class, type);
        var serializer = new Jackson2JsonRedisSerializer<List<?>>(mapper, javaType);
        return builder -> builder.withCacheConfiguration(name, RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl).disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(serializer)));
    }
}
