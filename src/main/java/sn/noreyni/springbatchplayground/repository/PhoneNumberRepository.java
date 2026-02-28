package sn.noreyni.springbatchplayground.repository;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.entity.PhoneNumber;

import java.util.UUID;

@Repository
public interface PhoneNumberRepository extends ReactiveCrudRepository<PhoneNumber, UUID> {

    Mono<Long> countByRangeId(UUID rangeId);
}
