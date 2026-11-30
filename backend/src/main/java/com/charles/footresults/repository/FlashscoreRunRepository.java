package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreRun;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashscoreRunRepository extends JpaRepository<FlashscoreRun, Long> {

    Optional<FlashscoreRun> findFirstByOrderByStartedAtDesc();
}
