package it.fightersprogram.progression.domain;

import java.time.LocalDate;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyChallengeProgressRepository extends JpaRepository<DailyChallengeProgress, DailyChallengeProgressId> {

    @Modifying
    @Query(value = """
            INSERT INTO daily_challenge_progress (user_id, challenge_date, template_code, progress)
            VALUES (:userId, :challengeDate, :templateCode, 1)
            ON CONFLICT (user_id, challenge_date, template_code)
            DO UPDATE SET progress = LEAST(:target, daily_challenge_progress.progress + 1)
            """, nativeQuery = true)
    int increment(@Param("userId") long userId, @Param("challengeDate") LocalDate challengeDate,
            @Param("templateCode") String templateCode, @Param("target") int target);
}
