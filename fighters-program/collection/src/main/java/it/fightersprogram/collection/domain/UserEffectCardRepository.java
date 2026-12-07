package it.fightersprogram.collection.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserEffectCardRepository extends JpaRepository<UserEffectCard, UserEffectCardId> {

    List<UserEffectCard> findByUserId(long userId);
}
