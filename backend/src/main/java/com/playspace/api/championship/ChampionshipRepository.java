package com.playspace.api.championship;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository("tournamentChampionshipRepository")
public interface ChampionshipRepository extends JpaRepository<ChampionshipEvent, Long>,
        JpaSpecificationExecutor<ChampionshipEvent> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ChampionshipEvent c where c.id = :id")
    Optional<ChampionshipEvent> findByIdForUpdate(@Param("id") Long id);

    boolean existsByNameIgnoreCaseAndStartDate(String name, LocalDate startDate);

    boolean existsByNameIgnoreCase(String name);

    List<ChampionshipEvent> findTop12ByOrderByStartDateAsc();
}
