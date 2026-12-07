package it.fightersprogram.progression;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.domain.DailyChallengeProgressRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DailyChallengeProgressService {

    static final String CONSUMER_NAME = "daily-challenges";

    private final MatchDeduplicator deduplicator;
    private final DailyChallengeAssigner assigner;
    private final DailyChallengeProgressRepository progressRepository;
    private final Clock clock;

    @Transactional
    public void recordMatchFinished(MatchFinished event) {
        if (!deduplicator.tryClaim(CONSUMER_NAME, event.matchId())) {
            return;
        }
        LocalDate challengeDate = LocalDate.now(clock);
        advanceChallenges(event.challengerId(), challengeDate, Objects.equals(event.winnerId(), event.challengerId()));
        advanceChallenges(event.opponentId(), challengeDate, Objects.equals(event.winnerId(), event.opponentId()));
    }

    private void advanceChallenges(long userId, LocalDate challengeDate, boolean won) {
        for (DailyChallengeTemplate challenge : assigner.challengesFor(userId, challengeDate)) {
            if (advancesOn(challenge, won)) {
                progressRepository.increment(userId, challengeDate, challenge.code(), challenge.target());
            }
        }
    }

    private static boolean advancesOn(DailyChallengeTemplate challenge, boolean won) {
        return switch (challenge.type()) {
            case PLAY_MATCHES -> true;
            case WIN_MATCHES -> won;
        };
    }
}
