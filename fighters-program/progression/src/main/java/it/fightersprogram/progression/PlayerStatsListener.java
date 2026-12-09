package it.fightersprogram.progression;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import it.fightersprogram.matches.MatchFinished;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class PlayerStatsListener {

    private final PlayerStatsService playerStatsService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onMatchFinished(MatchFinished event) {
        try {
            playerStatsService.recordMatchFinished(event);
        } catch (RuntimeException ex) {
            log.error("Failed to update player stats for match {}", event.matchId(), ex);
        }
    }
}