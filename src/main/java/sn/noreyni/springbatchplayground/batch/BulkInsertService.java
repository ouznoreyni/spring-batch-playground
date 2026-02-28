package sn.noreyni.springbatchplayground.batch;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.Statement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

/**
 * High-performance bulk insert service using raw R2DBC multi-row INSERT statements.
 * Avoids ORM overhead for maximum throughput.
 */
@Service
public class BulkInsertService {

    private static final Logger log = LoggerFactory.getLogger(BulkInsertService.class);

    private final ConnectionFactory connectionFactory;
    private final Counter insertedCounter;
    private final Timer batchTimer;

    public BulkInsertService(ConnectionFactory connectionFactory, MeterRegistry meterRegistry) {
        this.connectionFactory = connectionFactory;
        this.insertedCounter = meterRegistry.counter("msisdn.phone_numbers.inserted");
        this.batchTimer = meterRegistry.timer("msisdn.batch.insert.duration");
    }

    /**
     * Bulk insert phone numbers using a multi-row VALUES INSERT.
     * Each MSISDN is formatted as "{ndc}{subscriberNumber}".
     * Runs within a single transaction per batch for atomicity.
     *
     * Uses ON CONFLICT DO NOTHING for idempotency (crash recovery).
     */
    public Mono<Integer> bulkInsertPhoneNumbers(List<Long> subscriberNumbers,
                                                 int nationalDestinationCode,
                                                 UUID rangeId) {
        if (subscriberNumbers.isEmpty()) {
            return Mono.just(0);
        }

        return Mono.usingWhen(
                Mono.from(connectionFactory.create()),
                connection -> batchTimer.record(() ->
                        executeInsert(connection, subscriberNumbers, nationalDestinationCode, rangeId)),
                connection -> Mono.from(connection.close())
        );
    }

    private Mono<Integer> executeInsert(Connection connection,
                                         List<Long> subscriberNumbers,
                                         int nationalDestinationCode,
                                         UUID rangeId) {
        return Mono.from(connection.beginTransaction())
                .then(Mono.defer(() -> {
                    // Build multi-row INSERT for phone_number
                    StringBuilder phoneSql = new StringBuilder(
                            "INSERT INTO phone_number(id, msisdn, status, range_id, created_at) VALUES ");
                    // Build multi-row INSERT for number_history
                    StringBuilder historySql = new StringBuilder(
                            "INSERT INTO number_history(id, msisdn, action, timestamp) VALUES ");

                    for (int i = 0; i < subscriberNumbers.size(); i++) {
                        if (i > 0) {
                            phoneSql.append(',');
                            historySql.append(',');
                        }
                        String msisdn = String.valueOf(nationalDestinationCode) + subscriberNumbers.get(i);
                        String phoneUuid = UUID.randomUUID().toString();
                        String historyUuid = UUID.randomUUID().toString();

                        phoneSql.append("('").append(phoneUuid).append("','")
                                .append(msisdn).append("','AVAILABLE','")
                                .append(rangeId).append("',NOW())");

                        historySql.append("('").append(historyUuid).append("','")
                                .append(msisdn).append("','CREATED',NOW())");
                    }

                    phoneSql.append(" ON CONFLICT (msisdn) DO NOTHING");
                    historySql.append(" ON CONFLICT DO NOTHING");

                    Statement phoneStmt = connection.createStatement(phoneSql.toString());
                    Statement historyStmt = connection.createStatement(historySql.toString());

                    return Flux.from(phoneStmt.execute())
                            .flatMap(result -> Mono.from(result.getRowsUpdated()))
                            .reduce(0L, Long::sum)
                            .flatMap(phoneInserted ->
                                    Flux.from(historyStmt.execute())
                                            .flatMap(result -> Mono.from(result.getRowsUpdated()))
                                            .reduce(0L, Long::sum)
                                            .map(historyInserted -> phoneInserted.intValue())
                            );
                }))
                .flatMap(count -> Mono.from(connection.commitTransaction())
                        .then(Mono.defer(() -> {
                            insertedCounter.increment(count);
                            return Mono.just(count);
                        })))
                .onErrorResume(error -> Mono.from(connection.rollbackTransaction())
                        .then(Mono.error(error)));
    }
}
