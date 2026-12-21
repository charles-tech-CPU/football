package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreTeamLink;
import com.charles.footresults.domain.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlashscoreTeamLinkRepository extends JpaRepository<FlashscoreTeamLink, String> {

    /** Fusion de clubs (TeamService.merge) : l'association FlashScore suit le club conserve. */
    @Modifying
    @Query("update FlashscoreTeamLink l set l.team = :target where l.team = :source")
    void reassignTeam(@Param("source") Team source, @Param("target") Team target);
}
