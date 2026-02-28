package sn.noreyni.springbatchplayground.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record GenerateRangeRequest(

        @NotBlank(message = "blockName is required")
        String blockName,

        @NotNull(message = "nationalDestinationCode is required")
        @Positive(message = "nationalDestinationCode must be positive")
        Integer nationalDestinationCode,

        @NotNull(message = "startSubscriberNumber is required")
        @Min(value = 770000000, message = "startSubscriberNumber must be >= 770000000")
        Long startSubscriberNumber,

        @NotNull(message = "endSubscriberNumber is required")
        Long endSubscriberNumber
) {}
