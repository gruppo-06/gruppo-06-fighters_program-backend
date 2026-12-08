package it.fightersprogram.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BattlePassClaimRepository extends JpaRepository<BattlePassClaim, BattlePassClaimId> {

    /**
     * Inserts the claim of a level only if it is not claimed yet and returns the number of inserted rows:
     * zero means another claim got there first, so the caller must not pay.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO battle_pass_claim (user_id, season_code, level)
            VALUES (:userId, :seasonCode, :level)
            ON CONFLICT (user_id, season_code, level) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") long userId, @Param("seasonCode") String seasonCode,
            @Param("level") int level);
}
