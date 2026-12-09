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
public class ProcessedMatchId implements Serializable {

    @Column(name = "consumer", length = 30, nullable = false)
    private String consumer;

    @Column(name = "match_id", nullable = false)
    private Long matchId;
}