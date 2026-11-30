package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreMatchLink;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashscoreMatchLinkRepository extends JpaRepository<FlashscoreMatchLink, String> {

    Optional<FlashscoreMatchLink> findByMatchId(Long matchId);
}
