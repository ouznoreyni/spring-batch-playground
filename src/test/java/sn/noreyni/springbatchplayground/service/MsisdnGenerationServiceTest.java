package sn.noreyni.springbatchplayground.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MsisdnGenerationServiceTest {

    @Mock
    private MsisdnRangeRepository rangeRepository;
    @Mock
    private BulkInsertService bulkInsertService;
    @Mock
    private RedisDistributedLock distributedLock;

    private MsisdnGenerationService service;

    private final MsisdnGenerationProperties properties = new MsisdnGenerationProperties(
            5000, 2, 600, 0L, 9999999L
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
        // NDC=77, start=100000, end=0 → computed start=770100000 > computed end=770000000
        var request = new GenerateRangeRequest("Test", "77", "0100000", "0000000");

        assertThrows(InvalidRangeException.class,
                () -> service.generateRange(request, null));
    }

    @Test
    @DisplayName("Should reject end above maximum subscriber number")
    void shouldRejectAboveMax() {
        // Use a service with smaller max (8999999) so that 9999999 exceeds it
        var restrictedProperties = new MsisdnGenerationProperties(5000, 2, 600, 0L, 8999999L);
        var restrictedService = new MsisdnGenerationServiceImpl(
                rangeRepository, bulkInsertService, distributedLock,
                restrictedProperties, new SimpleMeterRegistry()
        );

        var request = new GenerateRangeRequest("Test", "77", "0000000", "9999999");

        assertThrows(InvalidRangeException.class,
                () -> restrictedService.generateRange(request, null));
    }

    @Test
    @DisplayName("Should return 409 when lock is held by another process")
    void shouldRejectWhenLocked() {
        // NDC=77, start=0000000, end=0099999 → computed: 770000000 - 770099999
        var request = new GenerateRangeRequest("Test", "77", "0000000", "0099999");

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
        var request = new GenerateRangeRequest("Test", "77", "0000000", "0099999");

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
        // NDC=77, start=0000000, end=0099999 → computed: 770000000 - 770099999
        var request = new GenerateRangeRequest("Test", "77", "0000000", "0099999");

        MsisdnRange existing = new MsisdnRange();
        existing.setId(UUID.randomUUID());
        existing.setBlockName("Test");
        existing.setNationalDestinationCode(77);
        existing.setStartSubscriberNumber(770000000L);
        existing.setEndSubscriberNumber(770099999L);
        existing.setStatus(RangeStatus.DONE);
        existing.setTotalCount(100000);
        existing.setCreatedCount(100000);
        existing.setProgressPosition(100000);
        existing.setCreatedAt(OffsetDateTime.now());
        existing.setUpdatedAt(OffsetDateTime.now());

        when(rangeRepository.findByBoundaries(770000000L, 770099999L, 77))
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
        // NDC=77, start=0000000, end=0009999 → computed: 770000000 - 770009999
        var request = new GenerateRangeRequest("Range_7700", "77", "0000000", "0009999");

        when(rangeRepository.findByBoundaries(anyLong(), anyLong(), anyInt()))
                .thenReturn(Mono.empty());
        when(distributedLock.tryLock(anyLong(), anyLong()))
                .thenReturn(Mono.just(true));
        when(rangeRepository.findOverlap(anyLong(), anyLong()))
                .thenReturn(Mono.empty());

        MsisdnRange saved = new MsisdnRange();
        saved.setId(UUID.randomUUID());
        saved.setBlockName("Range_7700");
        saved.setNationalDestinationCode(77);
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
        // Async generation stubs (fire-and-forget, may not be invoked during test)
        when(bulkInsertService.bulkInsertPhoneNumbers(anyList(), any(UUID.class)))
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
