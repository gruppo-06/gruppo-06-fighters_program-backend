package it.fightersprogram.progression.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "player_stats")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerStats {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "matches_played", nullable = false)
    private int matchesPlayed;

    @Column(name = "matches_won", nullable = false)
    private int matchesWon;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public PlayerStats(long userId, Instant now) {
        this.userId = userId;
        this.matchesPlayed = 0;
        this.matchesWon = 0;
        this.updatedAt = now;
    }

    public void recordMatch(boolean won, Instant now) {
        this.matchesPlayed++;
        if (won) {
            this.matchesWon++;
        }
        this.updatedAt = now;
    }
}