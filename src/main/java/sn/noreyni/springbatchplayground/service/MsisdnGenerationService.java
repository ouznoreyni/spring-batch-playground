package sn.noreyni.springbatchplayground.service;

import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.dto.GenerateRangeRequest;
import sn.noreyni.springbatchplayground.dto.GenerateRangeResponse;
import sn.noreyni.springbatchplayground.dto.PagedResponse;
import sn.noreyni.springbatchplayground.dto.RangeStatusResponse;
import sn.noreyni.springbatchplayground.enums.RangeStatus;

import java.util.UUID;

public interface MsisdnGenerationService {

    /**
     * Generate MSISDN numbers for the given range.
     * Returns immediately with LOADING status, generation runs asynchronously.
     */
    Mono<GenerateRangeResponse> generateRange(GenerateRangeRequest request, String idempotencyKey);

    /**
     * Get the status/progress of a range generation.
     */
    Mono<RangeStatusResponse> getRangeStatus(UUID rangeId);

    /**
     * List ranges with keyset (cursor-based) pagination.
     * @param cursor opaque cursor token (null for first page)
     * @param size page size
     * @param status optional status filter
     */
    Mono<PagedResponse<GenerateRangeResponse>> listRanges(String cursor, int size, RangeStatus status);
}
