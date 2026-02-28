package sn.noreyni.springbatchplayground.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.dto.GenerateRangeRequest;
import sn.noreyni.springbatchplayground.dto.GenerateRangeResponse;
import sn.noreyni.springbatchplayground.dto.PagedResponse;
import sn.noreyni.springbatchplayground.dto.RangeStatusResponse;
import sn.noreyni.springbatchplayground.enums.RangeStatus;
import sn.noreyni.springbatchplayground.service.MsisdnGenerationService;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/msisdn-ranges")
public class MsisdnRangeController {

    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(2);

    private final MsisdnGenerationService generationService;

    public MsisdnRangeController(MsisdnGenerationService generationService) {
        this.generationService = generationService;
    }

    /**
     * POST /api/msisdn-ranges/generate
     * Starts MSISDN number generation for the given range.
     * Returns 202 Accepted with the range in LOADING status.
     * Generation runs asynchronously.
     */
    @PostMapping("/generate")
    public Mono<ResponseEntity<GenerateRangeResponse>> generateRange(
            @Valid @RequestBody GenerateRangeRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {

        return generationService.generateRange(request, idempotencyKey)
                .map(response -> ResponseEntity.status(HttpStatus.ACCEPTED).body(response))
                .timeout(REQUEST_TIMEOUT);
    }

    /**
     * GET /api/msisdn-ranges
     * Lists ranges with keyset (cursor-based) pagination.
     */
    @GetMapping
    public Mono<ResponseEntity<PagedResponse<GenerateRangeResponse>>> listRanges(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) RangeStatus status) {

        int clampedSize = Math.clamp(size, 1, 100);
        return generationService.listRanges(cursor, clampedSize, status)
                .map(ResponseEntity::ok);
    }

    /**
     * GET /api/msisdn-ranges/{id}/status
     * Returns the current generation progress.
     */
    @GetMapping("/{id}/status")
    public Mono<ResponseEntity<RangeStatusResponse>> getRangeStatus(@PathVariable UUID id) {
        return generationService.getRangeStatus(id)
                .map(ResponseEntity::ok);
    }
}
