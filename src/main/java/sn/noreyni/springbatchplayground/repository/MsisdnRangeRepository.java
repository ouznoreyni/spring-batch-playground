package sn.noreyni.springbatchplayground.repository;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.entity.MsisdnRange;

import java.time.OffsetDateTime;
import java.util.UUID;

@Repository
public interface MsisdnRangeRepository extends ReactiveCrudRepository<MsisdnRange, UUID> {

    /**
     * Check for overlapping ranges. Returns 1 if overlap exists, empty otherwise.
     * Uses the composite index idx_range_start_end for performance.
     */
    @Query("""
            SELECT 1 FROM msisdn_range
            WHERE NOT (end_subscriber_number < :start OR start_subscriber_number > :end)
            LIMIT 1
            """)
    Mono<Integer> findOverlap(long start, long end);

    /**
     * Update range status atomically.
     * Computes duration in seconds as (NOW() - created_at).
     */
    @Modifying
    @Query("""
            UPDATE msisdn_range
            SET status = :status,
                updated_at = NOW(),
                duration = EXTRACT(EPOCH FROM (NOW() - created_at))::BIGINT
            WHERE id = :id
            """)
    Mono<Integer> updateStatus(UUID id, String status);

    /**
     * Update progress: GREATEST ensures out-of-order concurrent batches
     * never regress the position, and created_count is incremented atomically.
     */
    @Modifying
    @Query("""
            UPDATE msisdn_range
            SET progress_position = GREATEST(progress_position, :progressPosition),
                created_count = created_count + :batchInserted,
                updated_at = NOW()
            WHERE id = :id
            """)
    Mono<Integer> updateProgress(UUID id, long progressPosition, int batchInserted);

    /**
     * Idempotency check: find existing range with same boundaries.
     */
    @Query("""
            SELECT * FROM msisdn_range
            WHERE start_subscriber_number = :start
              AND end_subscriber_number = :end
              AND national_destination_code = :ndc
            LIMIT 1
            """)
    Mono<MsisdnRange> findByBoundaries(long start, long end, int ndc);

    // ---- Keyset pagination queries ----

    /**
     * First page: no cursor, ordered by (created_at, id).
     */
    @Query("""
            SELECT * FROM msisdn_range
            ORDER BY created_at ASC, id ASC
            LIMIT :limit
            """)
    Flux<MsisdnRange> findFirstPage(int limit);

    /**
     * Next page using keyset cursor (created_at, id).
     */
    @Query("""
            SELECT * FROM msisdn_range
            WHERE (created_at, id) > (:cursorCreatedAt, :cursorId)
            ORDER BY created_at ASC, id ASC
            LIMIT :limit
            """)
    Flux<MsisdnRange> findNextPage(OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);

    /**
     * First page filtered by status.
     */
    @Query("""
            SELECT * FROM msisdn_range
            WHERE status = :status
            ORDER BY created_at ASC, id ASC
            LIMIT :limit
            """)
    Flux<MsisdnRange> findFirstPageByStatus(String status, int limit);

    /**
     * Next page filtered by status using keyset cursor.
     */
    @Query("""
            SELECT * FROM msisdn_range
            WHERE status = :status
              AND (created_at, id) > (:cursorCreatedAt, :cursorId)
            ORDER BY created_at ASC, id ASC
            LIMIT :limit
            """)
    Flux<MsisdnRange> findNextPageByStatus(String status, OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);
}
