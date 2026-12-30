package com.charles.footresults.repository;

import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.dto.MatchProgressRow;
import com.charles.footresults.dto.TeamPairCount;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRepository extends JpaRepository<Match, Long> {

    List<Match> findByCompetitionIdOrderByDateAscTimeAsc(Long competitionId);

    /** Matchs d'une competition parmi ces statuts (ex: joues et forfaits, cf. Match.isDecided). */
    List<Match> findByCompetitionIdAndStatusInOrderByDateAscTimeAsc(Long competitionId, List<MatchStatus> statuses);

    /** Matchs restant a jouer d'une competition (classement projete, cf. StandingsService). */
    List<Match> findByCompetitionIdAndStatusNot(Long competitionId, MatchStatus status);

    /** Reserve aux classements de phase (ex: phase de ligue LDC/EL/EC) : ne tient compte que des matchs dont le round_label contient ce fragment. */
    List<Match> findByCompetitionIdAndStatusInAndRoundLabelContainingIgnoreCaseOrderByDateAscTimeAsc(
            Long competitionId, List<MatchStatus> statuses, String roundLabelPart);

    /** Tous les matchs d'une journee (affiches du calendrier, cf. FeaturedMatchService). */
    List<Match> findByCompetitionIdAndRoundLabel(Long competitionId, String roundLabel);

    /** Avancement de toutes les competitions de ces types en une requete (cf. CompetitionProgressService). */
    @Query("SELECT new com.charles.footresults.dto.MatchProgressRow(c.id, m.roundLabel, m.date, m.time, "
            + "m.score1, m.score2, m.status, t1.name, t2.name) "
            + "FROM Match m JOIN m.competition c JOIN m.team1 t1 JOIN m.team2 t2 WHERE c.type IN :types")
    List<MatchProgressRow> findProgressRows(@Param("types") List<CompetitionType> types);

    List<Match> findByTeam1_IdOrTeam2_IdOrderByDateDesc(Long team1Id, Long team2Id);

    /** Matchs joues (2 scores saisis) de ces equipes, equipes et competition chargees (formes, cf. TeamProfileService). */
    @Query("SELECT m FROM Match m JOIN FETCH m.competition JOIN FETCH m.team1 JOIN FETCH m.team2 "
            + "WHERE (m.team1.id IN :teamIds OR m.team2.id IN :teamIds) "
            + "AND m.score1 IS NOT NULL AND m.score2 IS NOT NULL")
    List<Match> findPlayedByTeams(@Param("teamIds") Collection<Long> teamIds);

    /** Matchs d'une equipe, toutes competitions (suppression d'une equipe, cf. TeamService.delete). */
    long countByTeam1_IdOrTeam2_Id(Long team1Id, Long team2Id);

    /** Nombre de matchs de chaque affiche, toutes competitions (doublons de clubs, cf. TeamDuplicateService). */
    @Query("SELECT new com.charles.footresults.dto.TeamPairCount(m.team1.id, m.team2.id, COUNT(m)) "
            + "FROM Match m GROUP BY m.team1.id, m.team2.id")
    List<TeamPairCount> countByPair();

    /** Toutes les confrontations entre deux equipes, a domicile comme a l'exterieur (tete-a-tete). */
    @Query("SELECT m FROM Match m WHERE (m.team1.id = :a AND m.team2.id = :b) OR (m.team1.id = :b AND m.team2.id = :a)")
    List<Match> findBetween(@Param("a") Long teamA, @Param("b") Long teamB);

    /** Tous les matchs LDC/EL/EC (tous tours, tous statuts) pour le recalcul des points et du statut "encore en course" UEFA (cf. UefaRankingService). */
    List<Match> findByCompetition_CodeIn(List<String> competitionCodes);

    /** Matchs reportes/suspendus, toutes competitions confondues : jamais borne par une limite,
     * contrairement a findUpcoming qui ne renvoie que les N prochains matchs par date. */
    List<Match> findByStatusInOrderByDateAscTimeAsc(List<MatchStatus> statuses);

    /** Calendrier international (selections nationales, toutes confederations) : volume raisonnable
     * pour une seule saison (quelques centaines de matchs), pas besoin de pagination cote serveur. */
    List<Match> findByCompetition_TypeAndCompetition_SeasonOrderByDateAscTimeAsc(CompetitionType type, Integer season);

    /** Tous les matchs joues de selections nationales, toutes saisons (classement mondial Elo, cf. InternationalRankingService). */
    List<Match> findByCompetition_TypeAndStatus(CompetitionType type, MatchStatus status);

    /** Matchs avec leur score parmi ces statuts (joues et forfaits) ; ceux sans date (tours de qualif.
     * coupes d'Europe sans date exploitable) rejetes en fin de liste. */
    @Query("SELECT m FROM Match m WHERE m.status IN :statuses AND m.score1 IS NOT NULL AND m.score2 IS NOT NULL "
            + "ORDER BY m.date DESC NULLS LAST, m.time DESC NULLS LAST")
    List<Match> findRecentByStatusIn(@Param("statuses") List<MatchStatus> statuses, Pageable pageable);

    /**
     * Matchs a venir (SCHEDULED, et FORFEIT tant que son score n'est pas saisi ; les reportes/suspendus
     * ont leur propre onglet dedie, un forfait avec son score est un resultat acquis),
     * avec filtre optionnel par type de competition (championnat/coupe nationale) ou par code
     * (LDC/EL/EC) et vraie pagination cote base (le calendrier agrege ~8000 matchs toutes
     * competitions confondues, hors de question de tout charger cote client a chaque fois).
     */
    @Query("SELECT m FROM Match m WHERE m.status NOT IN :excludedStatuses "
            + "AND NOT (m.status = com.charles.footresults.domain.MatchStatus.FORFEIT "
            + "AND m.score1 IS NOT NULL AND m.score2 IS NOT NULL) "
            + "AND (:type IS NULL OR m.competition.type = :type) "
            + "AND (:code IS NULL OR m.competition.code = :code) "
            + "ORDER BY m.date ASC NULLS LAST, m.time ASC NULLS LAST")
    Page<Match> findUpcomingFiltered(
            @Param("excludedStatuses") List<MatchStatus> excludedStatuses,
            @Param("type") CompetitionType type,
            @Param("code") String code,
            Pageable pageable);
}
