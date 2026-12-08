package it.fightersprogram.progression.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "battle_pass_progress")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BattlePassProgress {

    @EmbeddedId
    private BattlePassProgressId id;

    @Column(name = "xp", nullable = false)
    private int xp;

    public BattlePassProgress(long userId, String seasonCode, int xp) {
        this.id = new BattlePassProgressId(userId, seasonCode);
        this.xp = xp;
    }
}
