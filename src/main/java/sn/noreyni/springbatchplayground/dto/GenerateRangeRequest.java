package sn.noreyni.springbatchplayground.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record GenerateRangeRequest(

        @NotBlank(message = "blockName is required")
        String blockName,

        @NotBlank(message = "nationalDestinationCode is required")
        @Pattern(regexp = "\\d{2}", message = "nationalDestinationCode must be exactly 2 digits")
        String nationalDestinationCode,

        @NotBlank(message = "startSubscriberNumber is required")
        @Pattern(regexp = "\\d{7}", message = "startSubscriberNumber must be exactly 7 digits")
        String startSubscriberNumber,

        @NotBlank(message = "endSubscriberNumber is required")
        @Pattern(regexp = "\\d{7}", message = "endSubscriberNumber must be exactly 7 digits")
        String endSubscriberNumber
) {}