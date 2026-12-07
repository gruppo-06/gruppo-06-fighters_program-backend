package it.fightersprogram.progression.domain;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "user_trophy")
@IdClass(UserTrophyId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserTrophy {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Id
    @Column(name = "trophy_code", length = 30, nullable = false)
    private String trophyCode;

    @Column(name = "claimed_at", nullable = false)
    private OffsetDateTime claimedAt;

    public UserTrophy(long userId, String trophyCode, OffsetDateTime claimedAt) {
        this.userId = userId;
        this.trophyCode = trophyCode;
        this.claimedAt = claimedAt;
    }
}
