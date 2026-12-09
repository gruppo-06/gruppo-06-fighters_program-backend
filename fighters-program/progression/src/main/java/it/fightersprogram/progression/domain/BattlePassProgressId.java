package it.fightersprogram.progression.domain;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class BattlePassProgressId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "season_code", length = 20, nullable = false)
    private String seasonCode;
}
