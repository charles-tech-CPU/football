package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreProposal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashscoreProposalRepository extends JpaRepository<FlashscoreProposal, Long> {

    List<FlashscoreProposal> findByStateOrderByMatch_DateAscIdAsc(String state);

    List<FlashscoreProposal> findByMatchId(Long matchId);
}
