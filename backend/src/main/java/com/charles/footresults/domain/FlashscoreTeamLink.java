package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Club FlashScore (identifiant de participant) associe a un club de l'appli (cf. V141). */
@Entity
@Table(name = "flashscore_team")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreTeamLink {

    @Id
    @Column(name = "flashscore_id", length = 16)
    private String flashscoreId;

    @Column(name = "flashscore_name", nullable = false, length = 120)
    private String flashscoreName;

    @ManyToOne(optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;
}
