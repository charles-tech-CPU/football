package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreSource;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashscoreSourceRepository extends JpaRepository<FlashscoreSource, String> {

    List<FlashscoreSource> findByEnabledTrueOrderByCompetitionCode();
}
