package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Page FlashScore d'une competition suivie par l'import nocturne (cf. V141). */
@Entity
@Table(name = "flashscore_source")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreSource {

    @Id
    @Column(name = "competition_code", length = 40)
    private String competitionCode;

    /** Chemin de la competition, ex: "/football/france/ligue-1/" (la page lue est path + "calendrier/"). */
    @Column(nullable = false, length = 200)
    private String path;

    @Column(nullable = false)
    private boolean enabled = true;

    /** Groupe de phase 2 a ne pas importer (texte contenu dans son nom, sans accents ni casse) ; null = aucun. */
    @Column(name = "ignored_group", length = 80)
    private String ignoredGroup;

    /** Journees de la saison reguliere, si la phase 2 repart a "Journée 1" sur FlashScore ; null sinon. */
    @Column(name = "regular_rounds")
    private Integer regularRounds;
}
