package com.charles.footresults.repository;

import com.charles.footresults.domain.MatchPrediction;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchPredictionRepository extends JpaRepository<MatchPrediction, Long> {

    List<MatchPrediction> findByMatchIdIn(Collection<Long> matchIds);
}
