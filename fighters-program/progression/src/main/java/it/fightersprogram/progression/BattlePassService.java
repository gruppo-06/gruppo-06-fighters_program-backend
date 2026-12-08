package it.fightersprogram.progression;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.domain.BattlePassProgressRepository;
import lombok.RequiredArgsConstructor;

/**
 * Battle pass XP of the running season: every finished match inside the season window gives the match XP to
 * both players and the win XP extra to the winner, so a draw pays only the match XP. A match outside the
 * season awards nothing. The level of an XP total is the highest level whose threshold it has reached.
 */
@Service
@RequiredArgsConstructor
public class BattlePassService {

    static final String CONSUMER_NAME = "battle-pass";

    private final MatchDeduplicator deduplicator;
    private final BattlePassProgressRepository progressRepository;
    private final BattlePassProperties properties;
    private final Clock clock;

    @Transactional
    public void recordMatchFinished(MatchFinished event) {
        if (!deduplicator.tryClaim(CONSUMER_NAME, event.matchId())) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        if (!properties.isActiveOn(today)) {
            return;
        }
        addXp(event.challengerId(), Objects.equals(event.winnerId(), event.challengerId()));
        addXp(event.opponentId(), Objects.equals(event.winnerId(), event.opponentId()));
    }

    /**
     * The level of a player holding the given total season XP: the highest level whose required XP is
     * reached, 0 before the first level.
     */
    public int levelOf(int xp) {
        int level = 0;
        for (int requiredXp : properties.levels()) {
            if (requiredXp > xp) {
                break;
            }
            level++;
        }
        return level;
    }

    private void addXp(long userId, boolean won) {
        int xp = properties.xpPerMatch() + (won ? properties.xpPerWin() : 0);
        progressRepository.addXp(userId, properties.seasonCode(), xp);
    }
}
