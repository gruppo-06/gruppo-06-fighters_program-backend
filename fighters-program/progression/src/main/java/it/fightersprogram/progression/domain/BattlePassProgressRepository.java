package it.fightersprogram.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BattlePassProgressRepository extends JpaRepository<BattlePassProgress, BattlePassProgressId> {

    /**
     * Adds XP to the season progress of a player, creating the row on the first award.
     */
    @Modifying
    @Query(value = """
            INSERT INTO battle_pass_progress (user_id, season_code, xp)
            VALUES (:userId, :seasonCode, :xp)
            ON CONFLICT (user_id, season_code)
            DO UPDATE SET xp = battle_pass_progress.xp + :xp
            """, nativeQuery = true)
    int addXp(@Param("userId") long userId, @Param("seasonCode") String seasonCode, @Param("xp") int xp);
}
