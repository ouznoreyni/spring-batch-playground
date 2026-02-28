package sn.noreyni.springbatchplayground.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import sn.noreyni.springbatchplayground.batch.BulkInsertService;
import sn.noreyni.springbatchplayground.config.MsisdnGenerationProperties;
import sn.noreyni.springbatchplayground.dto.GenerateRangeRequest;
import sn.noreyni.springbatchplayground.entity.MsisdnRange;
import sn.noreyni.springbatchplayground.enums.RangeStatus;
import sn.noreyni.springbatchplayground.exception.InvalidRangeException;
import sn.noreyni.springbatchplayground.exception.RangeLockedException;
import sn.noreyni.springbatchplayground.exception.RangeOverlapException;
import sn.noreyni.springbatchplayground.lock.RedisDistributedLock;
import sn.noreyni.springbatchplayground.repository.MsisdnRangeRepository;
import sn.noreyni.springbatchplayground.service.impl.MsisdnGenerationServiceImpl;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MsisdnGenerationServiceTest {

    @Mock
    private MsisdnRangeRepository rangeRepository;
    @Mock
    private BulkInsertService bulkInsertService;
    @Mock
    private RedisDistributedLock distributedLock;

    private MsisdnGenerationService service;

    private final MsisdnGenerationProperties properties = new MsisdnGenerationProperties(
            5000, 2, 600, 770000000L, 779999999L
    );

    @BeforeEach
    void setUp() {
        service = new MsisdnGenerationServiceImpl(
                rangeRepository, bulkInsertService, distributedLock,
                properties, new SimpleMeterRegistry()
        );
    }

    @Test
    @DisplayName("Should reject range where start >= end")
    void shouldRejectInvalidOrder() {
        var request = new GenerateRangeRequest("Test", 221, 770100000L, 770000000L);

        StepVerifier.create(service.generateRange(request, null))
                .expectError(InvalidRangeException.class)
                .verify();
    }

    @Test
    @DisplayName("Should reject start below minimum")
    void shouldRejectBelowMin() {
        var request = new GenerateRangeRequest("Test", 221, 760000000L, 770999999L);

        StepVerifier.create(service.generateRange(request, null))
                .expectError(InvalidRangeException.class)
                .verify();
    }

    @Test
    @DisplayName("Should reject end above maximum")
    void shouldRejectAboveMax() {
        var request = new GenerateRangeRequest("Test", 221, 770000000L, 790000000L);

        StepVerifier.create(service.generateRange(request, null))
                .expectError(InvalidRangeException.class)
                .verify();
    }

    @Test
    @DisplayName("Should return 409 when lock is held by another process")
    void shouldRejectWhenLocked() {
        var request = new GenerateRangeRequest("Test", 221, 770000000L, 770099999L);

        when(rangeRepository.findByBoundaries(anyLong(), anyLong(), anyInt()))
                .thenReturn(Mono.empty());
        when(distributedLock.tryLock(anyLong(), anyLong()))
                .thenReturn(Mono.just(false));

        StepVerifier.create(service.generateRange(request, null))
                .expectError(RangeLockedException.class)
                .verify();
    }

    @Test
    @DisplayName("Should return 409 when range overlaps existing")
    void shouldRejectOverlap() {
        var request = new GenerateRangeRequest("Test", 221, 770000000L, 770099999L);

        when(rangeRepository.findByBoundaries(anyLong(), anyLong(), anyInt()))
                .thenReturn(Mono.empty());
        when(distributedLock.tryLock(anyLong(), anyLong()))
                .thenReturn(Mono.just(true));
        when(rangeRepository.findOverlap(anyLong(), anyLong()))
                .thenReturn(Mono.just(1));
        when(distributedLock.unlock(anyLong(), anyLong()))
                .thenReturn(Mono.just(true));

        StepVerifier.create(service.generateRange(request, null))
                .expectError(RangeOverlapException.class)
                .verify();
    }

    @Test
    @DisplayName("Should return existing range for idempotency (DONE status)")
    void shouldReturnExistingDoneRange() {
        var request = new GenerateRangeRequest("Test", 221, 770000000L, 770099999L);

        MsisdnRange existing = new MsisdnRange();
        existing.setId(UUID.randomUUID());
        existing.setBlockName("Test");
        existing.setNationalDestinationCode(221);
        existing.setStartSubscriberNumber(770000000L);
        existing.setEndSubscriberNumber(770099999L);
        existing.setStatus(RangeStatus.DONE);
        existing.setTotalCount(100000);
        existing.setCreatedCount(100000);
        existing.setProgressPosition(100000);
        existing.setCreatedAt(OffsetDateTime.now());
        existing.setUpdatedAt(OffsetDateTime.now());

        when(rangeRepository.findByBoundaries(770000000L, 770099999L, 221))
                .thenReturn(Mono.just(existing));

        StepVerifier.create(service.generateRange(request, null))
                .expectNextMatches(response ->
                        response.status() == RangeStatus.DONE
                                && response.totalCount() == 100000)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should create range and start async generation")
    void shouldCreateAndGenerate() {
        var request = new GenerateRangeRequest("Range_7700", 221, 770000000L, 770009999L);

        when(rangeRepository.findByBoundaries(anyLong(), anyLong(), anyInt()))
                .thenReturn(Mono.empty());
        when(distributedLock.tryLock(anyLong(), anyLong()))
                .thenReturn(Mono.just(true));
        when(rangeRepository.findOverlap(anyLong(), anyLong()))
                .thenReturn(Mono.empty());

        MsisdnRange saved = new MsisdnRange();
        saved.setId(UUID.randomUUID());
        saved.setBlockName("Range_7700");
        saved.setNationalDestinationCode(221);
        saved.setStartSubscriberNumber(770000000L);
        saved.setEndSubscriberNumber(770009999L);
        saved.setStatus(RangeStatus.LOADING);
        saved.setTotalCount(10000);
        saved.setCreatedCount(0);
        saved.setProgressPosition(0);
        saved.setCreatedAt(OffsetDateTime.now());
        saved.setUpdatedAt(OffsetDateTime.now());

        when(rangeRepository.save(any(MsisdnRange.class)))
                .thenReturn(Mono.just(saved));
        // Mock for async generation (will run in background)
        when(bulkInsertService.bulkInsertPhoneNumbers(anyList(), anyInt(), any(UUID.class)))
                .thenReturn(Mono.just(5000));
        when(rangeRepository.updateProgress(any(UUID.class), anyLong(), anyInt()))
                .thenReturn(Mono.just(1));
        when(rangeRepository.updateStatus(any(UUID.class), anyString()))
                .thenReturn(Mono.just(1));
        when(distributedLock.unlock(anyLong(), anyLong()))
                .thenReturn(Mono.just(true));

        StepVerifier.create(service.generateRange(request, null))
                .expectNextMatches(response ->
                        response.status() == RangeStatus.LOADING
                                && response.totalCount() == 10000
                                && response.blockName().equals("Range_7700"))
                .verifyComplete();
    }
}
