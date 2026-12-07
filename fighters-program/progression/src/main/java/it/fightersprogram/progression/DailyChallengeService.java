package it.fightersprogram.progression;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.common.error.ConflictException;
import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.economy.CreditType;
import it.fightersprogram.progression.domain.DailyChallengeProgress;
import it.fightersprogram.progression.domain.DailyChallengeProgressId;
import it.fightersprogram.progression.domain.DailyChallengeProgressRepository;
import lombok.RequiredArgsConstructor;

/**
 * Today's daily challenges of a player (Europe/Rome game day) and the claim of their credit reward. The
 * assignment is deterministic for the whole day, reading the list has no side effects, and the claim marks
 * the challenge with a conditional update that only fires while it is unclaimed, so a concurrent double
 * claim pays exactly once.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DailyChallengeService {

    private final DailyChallengeAssigner assigner;
    private final DailyChallengeProgressRepository progressRepository;
    private final CreditService creditService;
    private final Clock clock;

    public DailyChallengesView today(long userId) {
        LocalDate date = LocalDate.now(clock);
        Map<String, DailyChallengeProgress> progressByCode = progressRepository
                .findByUserIdAndChallengeDate(userId, date).stream()
                .collect(Collectors.toMap(progress -> progress.getId().getTemplateCode(), Function.identity()));
        List<DailyChallengeView> challenges = assigner.challengesFor(userId, date).stream()
                .map(template -> toView(template, progressByCode.get(template.code())))
                .toList();
        return new DailyChallengesView(date, nextMidnight(date), challenges);
    }

    @Transactional
    public DailyChallengesView claim(long userId, String code) {
        LocalDate date = LocalDate.now(clock);
        DailyChallengeTemplate template = assignedToday(userId, date, code)
                .orElseThrow(() -> new NotFoundException("No daily challenge '" + code + "' is assigned today"));
        DailyChallengeProgress progress = progressRepository
                .findById(new DailyChallengeProgressId(userId, date, code))
                .orElse(null);
        if (progress == null || progress.getProgress() < template.target()) {
            throw new ConflictException("Daily challenge '" + code + "' is not complete yet");
        }
        if (progress.getClaimedAt() != null) {
            throw new ConflictException("Daily challenge '" + code + "' has already been claimed");
        }
        if (progressRepository.markClaimed(userId, date, code, OffsetDateTime.now(clock)) != 1) {
            throw new ConflictException("Daily challenge '" + code + "' has already been claimed");
        }
        creditService.credit(userId, template.rewardCredits(), CreditType.DAILY_CHALLENGE,
                "daily-challenge:" + userId + ":" + date + ":" + code, template.description());
        return today(userId);
    }

    private Optional<DailyChallengeTemplate> assignedToday(long userId, LocalDate date, String code) {
        return assigner.challengesFor(userId, date).stream()
                .filter(template -> template.code().equals(code))
                .findFirst();
    }

    private OffsetDateTime nextMidnight(LocalDate date) {
        return ZonedDateTime.of(date.plusDays(1), LocalTime.MIDNIGHT, clock.getZone()).toOffsetDateTime();
    }

    private static DailyChallengeView toView(DailyChallengeTemplate template, DailyChallengeProgress progress) {
        int current = progress == null ? 0 : progress.getProgress();
        return new DailyChallengeView(
                template.code(),
                template.description(),
                current,
                template.target(),
                current >= template.target(),
                progress != null && progress.getClaimedAt() != null,
                template.rewardCredits());
    }
}
