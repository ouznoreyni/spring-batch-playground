package sn.noreyni.springbatchplayground.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "msisdn.generation")
public record MsisdnGenerationProperties(
        int batchSize,
        int concurrency,
        int lockTtlSeconds,
        long minSubscriberNumber,
        long maxSubscriberNumber
) {
    public MsisdnGenerationProperties {
        if (batchSize <= 0) batchSize = 10000;
        if (concurrency <= 0) concurrency = 4;
        if (lockTtlSeconds <= 0) lockTtlSeconds = 600;
        if (minSubscriberNumber <= 0) minSubscriberNumber = 770000000L;
        if (maxSubscriberNumber <= 0) maxSubscriberNumber = 779999999L;
    }
}
