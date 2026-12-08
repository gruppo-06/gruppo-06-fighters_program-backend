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
@Table(name = "battle_pass_claim")
@IdClass(BattlePassClaimId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BattlePassClaim {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Id
    @Column(name = "season_code", length = 20, nullable = false)
    private String seasonCode;

    @Id
    @Column(name = "level", nullable = false)
    private Short level;

    @Column(name = "claimed_at", nullable = false)
    private OffsetDateTime claimedAt;
}
