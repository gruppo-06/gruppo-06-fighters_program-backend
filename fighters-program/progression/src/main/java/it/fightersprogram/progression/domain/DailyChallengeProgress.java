package it.fightersprogram.progression.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "daily_challenge_progress")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyChallengeProgress {

    @EmbeddedId
    private DailyChallengeProgressId id;

    @Column(name = "progress", nullable = false)
    private int progress;

    @Column(name = "claimed_at")
    private OffsetDateTime claimedAt;

    public DailyChallengeProgress(long userId, LocalDate challengeDate, String templateCode, int progress) {
        this.id = new DailyChallengeProgressId(userId, challengeDate, templateCode);
        this.progress = progress;
    }
}
