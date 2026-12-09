package it.fightersprogram.catalog.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "effect_card")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EffectCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Short id;

    private String code;

    private String name;

    private String description;

    private String effectType;

    private String imageFile;
}
