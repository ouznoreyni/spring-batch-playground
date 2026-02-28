package sn.noreyni.springbatchplayground.repository;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import sn.noreyni.springbatchplayground.entity.NumberHistory;

import java.util.UUID;

@Repository
public interface NumberHistoryRepository extends ReactiveCrudRepository<NumberHistory, UUID> {
}
