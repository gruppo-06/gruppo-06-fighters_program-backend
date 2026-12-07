package it.fightersprogram.progression;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.progression.domain.ProcessedMatchRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MatchDeduplicator {

    private final ProcessedMatchRepository processedMatchRepository;

    @Transactional
    public boolean tryClaim(String consumer, long matchId) {
        return processedMatchRepository.claim(consumer, matchId) > 0;
    }
}