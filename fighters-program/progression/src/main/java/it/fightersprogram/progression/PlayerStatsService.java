package it.fightersprogram.progression;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.domain.PlayerStats;
import it.fightersprogram.progression.domain.PlayerStatsRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PlayerStatsService {

    static final String CONSUMER_NAME = "player-stats";

    private final MatchDeduplicator deduplicator;
    private final PlayerStatsRepository playerStatsRepository;
    private final Clock clock;

    @Transactional
    public void recordMatchFinished(MatchFinished event) {
        if (!deduplicator.tryClaim(CONSUMER_NAME, event.matchId())) {
            return;
        }
        Instant now = Instant.now(clock);
        updatePlayer(event.challengerId(), Objects.equals(event.winnerId(), event.challengerId()), now);
        updatePlayer(event.opponentId(), Objects.equals(event.winnerId(), event.opponentId()), now);
    }

    private void updatePlayer(long userId, boolean won, Instant now) {
        PlayerStats stats = playerStatsRepository.findById(userId)
                .orElseGet(() -> new PlayerStats(userId, now));
        stats.recordMatch(won, now);
        playerStatsRepository.save(stats);
    }
}