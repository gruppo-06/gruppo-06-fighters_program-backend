package it.fightersprogram.progression;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.collection.CollectionService;
import it.fightersprogram.common.error.ConflictException;
import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.economy.CreditType;
import it.fightersprogram.progression.domain.PlayerStats;
import it.fightersprogram.progression.domain.PlayerStatsRepository;
import it.fightersprogram.progression.domain.UserTrophy;
import it.fightersprogram.progression.domain.UserTrophyId;
import it.fightersprogram.progression.domain.UserTrophyRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrophyService {

    static final String CLAIM_PREFIX = "trophy:";

    private final TrophyCatalog trophyCatalog;
    private final PlayerStatsRepository playerStatsRepository;
    private final UserTrophyRepository userTrophyRepository;
    private final CollectionService collectionService;
    private final CreditService creditService;
    private final Clock clock;

    public List<TrophyView> list(long userId) {
        Map<String, UserTrophy> claimedByCode = userTrophyRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(UserTrophy::getTrophyCode, Function.identity()));
        PlayerStats stats = playerStatsRepository.findById(userId).orElse(null);
        int collectedCards = collectionService.ownedQuantities(userId).size();
        return trophyCatalog.all().stream()
                .map(trophy -> toView(trophy, progressOf(trophy, stats, collectedCards), claimedByCode.get(trophy.code())))
                .toList();
    }

    @Transactional
    public TrophyView claim(long userId, String code) {
        TrophyDefinition trophy = trophyCatalog.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Unknown trophy code: " + code));
        if (userTrophyRepository.existsById(new UserTrophyId(userId, code))) {
            throw new ConflictException("Trophy '" + code + "' has already been claimed");
        }
        PlayerStats stats = playerStatsRepository.findById(userId).orElse(null);
        int collectedCards = collectionService.ownedQuantities(userId).size();
        int progress = progressOf(trophy, stats, collectedCards);
        if (progress < trophy.target()) {
            throw new ConflictException("Trophy '" + code + "' is not complete yet");
        }
        UserTrophy claimed;
        try {
            claimed = userTrophyRepository.saveAndFlush(new UserTrophy(userId, code, OffsetDateTime.now(clock)));
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("Trophy '" + code + "' has already been claimed");
        }
        if (trophy.rewardCredits() > 0) {
            creditService.credit(userId, trophy.rewardCredits(), CreditType.TROPHY,
                    CLAIM_PREFIX + userId + ":" + code, trophy.name());
        }
        return toView(trophy, progress, claimed);
    }

    private static int progressOf(TrophyDefinition trophy, PlayerStats stats, int collectedCards) {
        int current = switch (trophy.type()) {
            case WIN_MATCHES -> stats == null ? 0 : stats.getMatchesWon();
            case PLAY_MATCHES -> stats == null ? 0 : stats.getMatchesPlayed();
            case COLLECT_CARDS -> collectedCards;
        };
        return Math.min(trophy.target(), current);
    }

    private static TrophyView toView(TrophyDefinition trophy, int progress, UserTrophy claimed) {
        return new TrophyView(
                trophy.code(),
                trophy.name(),
                trophy.description(),
                progress,
                trophy.target(),
                progress >= trophy.target(),
                claimed != null,
                claimed == null ? null : claimed.getClaimedAt(),
                trophy.rewardCredits());
    }
}
