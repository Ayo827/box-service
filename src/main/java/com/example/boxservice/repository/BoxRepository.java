package com.example.boxservice.repository;

import com.example.boxservice.domain.Box;
import com.example.boxservice.domain.BoxState;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BoxRepository extends JpaRepository<Box, Long> {

    boolean existsByTxref(String txref);

    Optional<Box> findByTxref(String txref);

    /**
     * Locks the box row until the transaction ends, so that two requests cannot
     * both pass the weight check and overfill the box.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Box b where b.txref = :txref")
    Optional<Box> findByTxrefForUpdate(@Param("txref") String txref);

    @EntityGraph(attributePaths = "items")
    List<Box> findAllByOrderByTxref();

    @EntityGraph(attributePaths = "items")
    List<Box> findByStateInAndBatteryCapacityGreaterThanEqualOrderByTxref(
            Collection<BoxState> states, int minBattery);
}
