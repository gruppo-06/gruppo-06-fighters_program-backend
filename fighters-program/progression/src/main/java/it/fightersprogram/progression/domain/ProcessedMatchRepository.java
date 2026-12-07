package it.fightersprogram.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedMatchRepository extends JpaRepository<ProcessedMatch, ProcessedMatchId> {

    @Modifying
    @Query(value = "INSERT INTO processed_match (consumer, match_id) VALUES (:consumer, :matchId) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int claim(@Param("consumer") String consumer, @Param("matchId") long matchId);
}