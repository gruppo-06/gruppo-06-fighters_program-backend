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
public class DailyChallengeListener {

    private final DailyChallengeProgressService dailyChallengeProgressService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onMatchFinished(MatchFinished event) {
        try {
            dailyChallengeProgressService.recordMatchFinished(event);
        } catch (RuntimeException ex) {
            log.error("Failed to update daily challenge progress for match {}", event.matchId(), ex);
        }
    }
}
