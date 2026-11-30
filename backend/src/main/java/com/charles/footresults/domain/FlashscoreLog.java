package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ligne du journal d'un import FlashScore (cf. V141). kind : UPDATED (date / heure / statut mis a
 * jour), CREATED (match ajoute), PROPOSED (changement a valider), UNKNOWN_TEAM (club non reconnu),
 * NOT_CREATED (match absent non cree), PAGE_ERROR (page en echec), INFO.
 */
@Entity
@Table(name = "flashscore_log")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private Long runId;

    @Column(nullable = false, length = 30)
    private String kind;

    @Column(name = "competition_id")
    private Long competitionId;

    @Column(name = "match_id")
    private Long matchId;

    @Column(name = "flashscore_id", length = 16)
    private String flashscoreId;

    @Column(name = "flashscore_name", length = 120)
    private String flashscoreName;

    @Column(nullable = false, length = 500)
    private String message;
}
