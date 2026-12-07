package it.fightersprogram.progression.domain;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "processed_match")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedMatch {

    @EmbeddedId
    private ProcessedMatchId id;

    public ProcessedMatch(String consumer, long matchId) {
        this.id = new ProcessedMatchId(consumer, matchId);
    }
}