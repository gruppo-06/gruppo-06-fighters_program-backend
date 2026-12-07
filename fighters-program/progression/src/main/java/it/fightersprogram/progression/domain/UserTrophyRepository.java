package it.fightersprogram.progression.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserTrophyRepository extends JpaRepository<UserTrophy, UserTrophyId> {

    List<UserTrophy> findByUserId(long userId);
}
