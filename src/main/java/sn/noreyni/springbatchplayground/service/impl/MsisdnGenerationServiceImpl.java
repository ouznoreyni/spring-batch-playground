package sn.noreyni.springbatchplayground.service.impl;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import sn.noreyni.springbatchplayground.batch.BulkInsertService;
import sn.noreyni.springbatchplayground.config.MsisdnGenerationProperties;
import sn.noreyni.springbatchplayground.dto.CursorUtil;
import sn.noreyni.springbatchplayground.dto.GenerateRangeRequest;
import sn.noreyni.springbatchplayground.dto.GenerateRangeResponse;
import sn.noreyni.springbatchplayground.dto.PagedResponse;
import sn.noreyni.springbatchplayground.dto.RangeStatusResponse;
import sn.noreyni.springbatchplayground.entity.MsisdnRange;
import sn.noreyni.springbatchplayground.enums.RangeStatus;
import sn.noreyni.springbatchplayground.exception.InvalidRangeException;
import sn.noreyni.springbatchplayground.exception.RangeLockedException;
import sn.noreyni.springbatchplayground.exception.RangeOverlapException;
import sn.noreyni.springbatchplayground.lock.RedisDistributedLock;
import sn.noreyni.springbatchplayground.repository.MsisdnRangeRepository;
import sn.noreyni.springbatchplayground.service.MsisdnGenerationService;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class MsisdnGenerationServiceImpl implements MsisdnGenerationService {

    private static final Logger log = LoggerFactory.getLogger(MsisdnGenerationServiceImpl.class);

    private final MsisdnRangeRepository rangeRepository;
    private final BulkInsertService bulkInsertService;
    private final RedisDistributedLock distributedLock;
    private final MsisdnGenerationProperties properties;
    private final Timer generationTimer;

    public MsisdnGenerationServiceImpl(MsisdnRangeRepository rangeRepository,
                                        BulkInsertService bulkInsertService,
                                        RedisDistributedLock distributedLock,
                                        MsisdnGenerationProperties properties,
                                        MeterRegistry meterRegistry) {
        this.rangeRepository = rangeRepository;
        this.bulkInsertService = bulkInsertService;
        this.distributedLock = distributedLock;
        this.properties = properties;
        this.generationTimer = meterRegistry.timer("msisdn.generation.total.duration");
    }

    @Override
    public Mono<GenerateRangeResponse> generateRange(GenerateRangeRequest request, String idempotencyKey) {
        int ndc = Integer.parseInt(request.nationalDestinationCode());
        long rawStart = Long.parseLong(request.startSubscriberNumber());
        long rawEnd = Long.parseLong(request.endSubscriberNumber());
        // Compute effective start/end: national_destination_code + subscriber_number
        long multiplier = computeMultiplier();
        long start = ndc * multiplier + rawStart;
        long end = ndc * multiplier + rawEnd;

        // Step 1: Validate range bounds
        validateRange(start, end, rawStart, rawEnd);

        // Step 2: Idempotency - check if range already exists
        return rangeRepository.findByBoundaries(start, end, ndc)
                .flatMap(existing -> {
                    log.info("Range [{} - {}] already exists with status {}", start, end, existing.getStatus());
                    // If LOADING and crashed, we can resume
                    if (existing.getStatus() == RangeStatus.LOADING) {
                        return resumeGeneration(existing).thenReturn(toResponse(existing));
                    }
                    return Mono.just(toResponse(existing));
                })
                .switchIfEmpty(Mono.defer(() -> createAndGenerate(request)));
    }

    @Override
    public Mono<RangeStatusResponse> getRangeStatus(UUID rangeId) {
        return rangeRepository.findById(rangeId)
                .map(range -> new RangeStatusResponse(
                        range.getId(),
                        range.getBlockName(),
                        range.getStatus(),
                        range.getTotalCount(),
                        range.getCreatedCount(),
                        range.getTotalCount() > 0
                                ? (double) range.getCreatedCount() / range.getTotalCount() * 100
                                : 0
                ))
                .switchIfEmpty(Mono.error(new InvalidRangeException("Range not found: " + rangeId)));
    }

    @Override
    public Mono<PagedResponse<GenerateRangeResponse>> listRanges(String cursor, int size, RangeStatus status) {
        // Fetch size+1 to determine if there is a next page
        int fetchSize = size + 1;

        Flux<MsisdnRange> rangesFlux;
        if (cursor == null || cursor.isBlank()) {
            rangesFlux = (status != null)
                    ? rangeRepository.findFirstPageByStatus(status.name(), fetchSize)
                    : rangeRepository.findFirstPage(fetchSize);
        } else {
            CursorUtil.DecodedCursor decoded = CursorUtil.decode(cursor);
            rangesFlux = (status != null)
                    ? rangeRepository.findNextPageByStatus(status.name(), decoded.createdAt(), decoded.id(), fetchSize)
                    : rangeRepository.findNextPage(decoded.createdAt(), decoded.id(), fetchSize);
        }

        return rangesFlux.collectList()
                .map(ranges -> {
                    boolean hasNext = ranges.size() > size;
                    List<MsisdnRange> page = hasNext ? ranges.subList(0, size) : ranges;

                    String nextCursor = null;
                    if (hasNext) {
                        MsisdnRange last = page.getLast();
                        nextCursor = CursorUtil.encode(last.getCreatedAt(), last.getId());
                    }

                    List<GenerateRangeResponse> content = page.stream()
                            .map(this::toResponse)
                            .toList();

                    return new PagedResponse<>(content, nextCursor, hasNext, content.size());
                });
    }

    private long computeMultiplier() {
        int digits = String.valueOf(properties.maxSubscriberNumber()).length();
        return (long) Math.pow(10, digits);
    }

    private void validateRange(long start, long end, long rawStart, long rawEnd) {
        if (start >= end) {
            throw new InvalidRangeException("startSubscriberNumber must be < endSubscriberNumber");
        }
        if (rawStart < properties.minSubscriberNumber()) {
            throw new InvalidRangeException("startSubscriberNumber must be >= " + properties.minSubscriberNumber());
        }
        if (rawEnd > properties.maxSubscriberNumber()) {
            throw new InvalidRangeException("endSubscriberNumber must be <= " + properties.maxSubscriberNumber());
        }
    }

    /**
     * Create a new range and start async generation.
     */
    private Mono<GenerateRangeResponse> createAndGenerate(GenerateRangeRequest request) {
        int ndc = Integer.parseInt(request.nationalDestinationCode());
        long rawStart = Long.parseLong(request.startSubscriberNumber());
        long rawEnd = Long.parseLong(request.endSubscriberNumber());
        long multiplier = computeMultiplier();
        long start = ndc * multiplier + rawStart;
        long end = ndc * multiplier + rawEnd;

        // Step 3: Acquire distributed lock
        return distributedLock.tryLock(start, end)
                .flatMap(acquired -> {
                    if (Boolean.FALSE.equals(acquired)) {
                        return Mono.error(new RangeLockedException(
                                "Range [" + start + " - " + end + "] is currently being processed"));
                    }

                    // Step 4: Check for overlap in DB
                    return rangeRepository.findOverlap(start, end)
                            .flatMap(overlap -> {
                                // Overlap found, release lock
                                return distributedLock.unlock(start, end)
                                        .then(Mono.<GenerateRangeResponse>error(new RangeOverlapException(
                                                "Range [" + start + " - " + end + "] overlaps with an existing range")));
                            })
                            .switchIfEmpty(Mono.defer(() -> {
                                // No overlap, create range with LOADING status
                                long totalCount = end - start + 1;
                                MsisdnRange range = new MsisdnRange();
                                range.setBlockName(request.blockName());
                                range.setNationalDestinationCode(ndc);
                                range.setStartSubscriberNumber(start);
                                range.setEndSubscriberNumber(end);
                                range.setStatus(RangeStatus.LOADING);
                                range.setTotalCount(totalCount);
                                range.setCreatedCount(0);
                                range.setProgressPosition(0);
                                range.setCreatedAt(OffsetDateTime.now());
                                range.setUpdatedAt(OffsetDateTime.now());

                                return rangeRepository.save(range)
                                        .flatMap(savedRange -> {
                                            log.info("Range created: id={}, total={}", savedRange.getId(), totalCount);

                                            // Fire-and-forget: start async generation
                                            startAsyncGeneration(savedRange)
                                                    .subscribeOn(Schedulers.boundedElastic())
                                                    .subscribe();

                                            return Mono.just(toResponse(savedRange));
                                        });
                            }));
                });
    }

    /**
     * Resume generation for a range that was interrupted (crash recovery).
     */
    private Mono<Void> resumeGeneration(MsisdnRange range) {
        log.info("Resuming generation for range {} from position {}", range.getId(), range.getProgressPosition());
        startAsyncGeneration(range)
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe();
        return Mono.empty();
    }

    /**
     * Core generation logic using Flux with backpressure.
     * Generates numbers from progressPosition (or start) to end, in batches.
     * Each batch is a separate transaction.
     */
    private Mono<Void> startAsyncGeneration(MsisdnRange range) {
        long startFrom = range.getProgressPosition() > 0
                ? range.getStartSubscriberNumber() + range.getProgressPosition()
                : range.getStartSubscriberNumber();
        long end = range.getEndSubscriberNumber();
        int batchSize = properties.batchSize();
        int concurrency = properties.concurrency();
        UUID rangeId = range.getId();

        // Total numbers to generate: end - startFrom + 1
        long totalToGenerate = end - startFrom + 1;

        log.info("Starting generation: rangeId={}, from={}, to={}, total={}, batchSize={}, concurrency={}",
                rangeId, startFrom, end, totalToGenerate, batchSize, concurrency);

        Timer.Sample sample = Timer.start();

        // Flux.range only supports int; use Flux.generate for long ranges
        return Flux.<Long, Long>generate(
                        () -> startFrom,
                        (state, sink) -> {
                            if (state > end) {
                                sink.complete();
                            } else {
                                sink.next(state);
                            }
                            return state + 1;
                        })
                .buffer(batchSize)
                .flatMap(batch -> processBatch(batch, rangeId, range), concurrency)
                .then()
                .then(Mono.defer(() -> {
                    sample.stop(generationTimer);
                    log.info("Generation DONE for range {}", rangeId);
                    return rangeRepository.updateStatus(rangeId, RangeStatus.DONE.name())
                            .then(distributedLock.unlock(range.getStartSubscriberNumber(), range.getEndSubscriberNumber()))
                            .then();
                }))
                .onErrorResume(error -> {
                    log.error("Generation FAILED for range {}: {}", rangeId, error.getMessage(), error);
                    return rangeRepository.updateStatus(rangeId, RangeStatus.FAILED.name())
                            .then(distributedLock.unlock(range.getStartSubscriberNumber(), range.getEndSubscriberNumber()))
                            .then(Mono.empty());
                });
    }

    /**
     * Process a single batch: bulk insert + update progress atomically.
     * Uses GREATEST for progress_position and SQL increment for created_count
     * to be safe under concurrent batch execution.
     */
    private Mono<Integer> processBatch(List<Long> batch, UUID rangeId,
                                        MsisdnRange range) {
        return bulkInsertService.bulkInsertPhoneNumbers(batch, rangeId)
                .flatMap(insertedCount -> {
                    long progressPos = batch.getLast() - range.getStartSubscriberNumber() + 1;

                    if (log.isDebugEnabled()) {
                        log.debug("Batch done: rangeId={}, batchSize={}, inserted={}, progress={}",
                                rangeId, batch.size(), insertedCount, progressPos);
                    }

                    return rangeRepository.updateProgress(rangeId, progressPos, insertedCount)
                            .thenReturn(insertedCount);
                });
    }

    private GenerateRangeResponse toResponse(MsisdnRange range) {
        return new GenerateRangeResponse(
                range.getId(),
                range.getBlockName(),
                range.getNationalDestinationCode(),
                range.getStartSubscriberNumber(),
                range.getEndSubscriberNumber(),
                range.getStatus(),
                range.getTotalCount(),
                range.getCreatedCount(),
                range.getProgressPosition(),
                range.getCreatedAt(),
                range.getUpdatedAt(),
                range.getDuration()
        );
    }
}
