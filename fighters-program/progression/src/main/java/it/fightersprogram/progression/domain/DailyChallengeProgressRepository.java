package it.fightersprogram.progression.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyChallengeProgressRepository extends JpaRepository<DailyChallengeProgress, DailyChallengeProgressId> {

    @Query("""
            SELECT p FROM DailyChallengeProgress p
            WHERE p.id.userId = :userId AND p.id.challengeDate = :challengeDate
            """)
    List<DailyChallengeProgress> findByUserIdAndChallengeDate(@Param("userId") long userId,
            @Param("challengeDate") LocalDate challengeDate);

    @Modifying
    @Query(value = """
            INSERT INTO daily_challenge_progress (user_id, challenge_date, template_code, progress)
            VALUES (:userId, :challengeDate, :templateCode, 1)
            ON CONFLICT (user_id, challenge_date, template_code)
            DO UPDATE SET progress = LEAST(:target, daily_challenge_progress.progress + 1)
            """, nativeQuery = true)
    int increment(@Param("userId") long userId, @Param("challengeDate") LocalDate challengeDate,
            @Param("templateCode") String templateCode, @Param("target") int target);

    /**
     * Claims the reward of a challenge that is still unclaimed and returns the number of updated rows: zero
     * means another claim got there first, so the caller must not pay.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE daily_challenge_progress
            SET claimed_at = :claimedAt
            WHERE user_id = :userId AND challenge_date = :challengeDate AND template_code = :templateCode
              AND claimed_at IS NULL
            """, nativeQuery = true)
    int markClaimed(@Param("userId") long userId, @Param("challengeDate") LocalDate challengeDate,
            @Param("templateCode") String templateCode, @Param("claimedAt") OffsetDateTime claimedAt);
}
