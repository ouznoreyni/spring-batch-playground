package sn.noreyni.springbatchplayground.dto;

import sn.noreyni.springbatchplayground.enums.RangeStatus;

import java.util.UUID;

public record RangeStatusResponse(
        UUID id,
        String blockName,
        RangeStatus status,
        long totalCount,
        long createdCount,
        double progressPercentage
) {}
