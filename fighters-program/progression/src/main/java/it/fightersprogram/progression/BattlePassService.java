package it.fightersprogram.progression;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.common.error.ConflictException;
import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.cosmetics.SkinService;
import it.fightersprogram.cosmetics.SkinView;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.economy.CreditType;
import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.domain.BattlePassClaimId;
import it.fightersprogram.progression.domain.BattlePassClaimRepository;
import it.fightersprogram.progression.domain.BattlePassProgress;
import it.fightersprogram.progression.domain.BattlePassProgressId;
import it.fightersprogram.progression.domain.BattlePassProgressRepository;
import lombok.RequiredArgsConstructor;

/**
 * Battle pass XP of the running season: every finished match inside the season window gives the match XP to
 * both players and the win XP extra to the winner, so a draw pays only the match XP. A match after the season
 * awards nothing. The level of an XP total is the highest level whose threshold it has reached. Claiming a
 * reached level stores the claim and grants its configured reward in the same transaction; levels reached before
 * the season ends remain claimable for the configured claim grace days, then claims are refused.
 */
@Service
@RequiredArgsConstructor
public class BattlePassService {

    static final String CONSUMER_NAME = "battle-pass";
    static final String CLAIM_PREFIX = "battle-pass:";
    static final String SKIN_GRANT_REASON = "BATTLE_PASS";

    private final MatchDeduplicator deduplicator;
    private final BattlePassProgressRepository progressRepository;
    private final BattlePassClaimRepository claimRepository;
    private final BattlePassProperties properties;
    private final CreditService creditService;
    private final SkinService skinService;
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
     * The battle pass of the running season without side effects: the season window, the player's XP and level,
     * the XP the next level needs (null at the last level) and every level with its reward and claim state.
     */
    @Transactional(readOnly = true)
    public BattlePassView view(long userId) {
        String seasonCode = properties.seasonCode();
        int xp = progressRepository.findById(new BattlePassProgressId(userId, seasonCode))
                .map(BattlePassProgress::getXp)
                .orElse(0);
        int level = levelOf(xp);
        Set<Integer> claimedLevels = claimRepository.findAllByUserIdAndSeasonCode(userId, seasonCode).stream()
                .map(claim -> claim.getLevel().intValue())
                .collect(Collectors.toSet());
        List<BattlePassLevelView> levels = IntStream.rangeClosed(1, properties.levels().size())
                .mapToObj(levelNumber -> new BattlePassLevelView(
                        levelNumber,
                        properties.levels().get(levelNumber - 1),
                        rewardView(properties.rewardFor(levelNumber)),
                        levelNumber <= level,
                        claimedLevels.contains(levelNumber)))
                .toList();
        Integer nextLevelXp = level < properties.levels().size() ? properties.levels().get(level) : null;
        return new BattlePassView(seasonCode, properties.startsOn(), properties.endsOn(),
                properties.isActiveOn(LocalDate.now(clock)), xp, level, nextLevelXp, levels);
    }

    /**
     * Claims a reached level of the running season and grants its reward. The claim and the reward are written
     * in one transaction, so a failed grant leaves the level claimable. A concurrent double claim inserts only
     * one row and pays once.
     */
    @Transactional
    public BattlePassView claim(long userId, int level) {
        if (level < 1 || level > properties.levels().size()) {
            throw new NotFoundException("Battle pass level not found: " + level);
        }
        if (!properties.isClaimWindowOpenOn(LocalDate.now(clock))) {
            throw new ConflictException(
                    "The battle pass claim window closed on " + properties.claimsCloseOn());
        }
        String seasonCode = properties.seasonCode();
        int xp = progressRepository.findById(new BattlePassProgressId(userId, seasonCode))
                .map(BattlePassProgress::getXp)
                .orElse(0);
        if (levelOf(xp) < level) {
            throw new ConflictException("Battle pass level " + level + " has not been reached yet");
        }
        BattlePassClaimId claimId = new BattlePassClaimId(userId, seasonCode, (short) level);
        if (claimRepository.existsById(claimId)) {
            throw new ConflictException("Battle pass level " + level + " has already been claimed");
        }
        if (claimRepository.insertIfAbsent(userId, seasonCode, level) != 1) {
            throw new ConflictException("Battle pass level " + level + " has already been claimed");
        }
        grant(userId, properties.rewardFor(level));
        return view(userId);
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

    private BattlePassRewardView rewardView(BattlePassReward reward) {
        return switch (reward.type()) {
            case CREDITS -> new BattlePassRewardView(reward.type().name(), reward.amount(), null);
            case SKIN -> {
                SkinView skin = skinService.findByCode(reward.skinCode());
                yield new BattlePassRewardView(reward.type().name(), null,
                        new BattlePassSkinView(skin.code(), skin.name()));
            }
        };
    }

    private void grant(long userId, BattlePassReward reward) {
        switch (reward.type()) {
            case CREDITS -> creditService.credit(userId, reward.amount(), CreditType.BATTLE_PASS,
                    CLAIM_PREFIX + userId + ":" + properties.seasonCode() + ":" + reward.level(),
                    "Pass battaglia livello " + reward.level());
            case SKIN -> {
                SkinView skin = skinService.findByCode(reward.skinCode());
                skinService.grant(userId, skin.id(), SKIN_GRANT_REASON);
            }
        }
    }
}
