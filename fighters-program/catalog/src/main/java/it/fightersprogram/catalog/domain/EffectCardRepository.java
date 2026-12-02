package it.fightersprogram.catalog.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EffectCardRepository extends JpaRepository<EffectCard, Short> {

    Optional<EffectCard> findByCode(String code);

    List<EffectCard> findAllByOrderByCodeAsc();

    List<EffectCard> findAllByCodeIn(Collection<String> codes);
}
