package sn.noreyni.springbatchplayground.dto;

import sn.noreyni.springbatchplayground.enums.RangeStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record GenerateRangeResponse(
        UUID id,
        String blockName,
        int nationalDestinationCode,
        long startSubscriberNumber,
        long endSubscriberNumber,
        RangeStatus status,
        long totalCount,
        long createdCount,
        long progressPosition,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Long duration
) {}
