package it.fightersprogram.collection.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "user_effect_card")
@IdClass(UserEffectCardId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserEffectCard {

    @Id
    private Long userId;

    @Id
    private Short effectCardId;

    public UserEffectCard(long userId, short effectCardId) {
        this.userId = userId;
        this.effectCardId = effectCardId;
    }
}
