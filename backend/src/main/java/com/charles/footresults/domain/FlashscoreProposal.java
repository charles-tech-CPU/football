package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Changement FlashScore propose pour un match retouche a la main (cf. V141) : a valider ou refuser
 * depuis l'ecran "Mises a jour FlashScore". state : PENDING, APPLIED, REJECTED.
 */
@Entity
@Table(name = "flashscore_proposal")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreProposal {

    public static final String PENDING = "PENDING";
    public static final String APPLIED = "APPLIED";
    public static final String REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @Column(name = "old_date")
    private LocalDate oldDate;

    @Column(name = "old_time")
    private LocalTime oldTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", nullable = false, length = 20)
    private MatchStatus oldStatus;

    @Column(name = "new_date")
    private LocalDate newDate;

    @Column(name = "new_time")
    private LocalTime newTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private MatchStatus newStatus;

    @Column(nullable = false, length = 20)
    private String state;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    /** Meme cible (date, heure, statut) que celle donnee. */
    public boolean proposes(LocalDate date, LocalTime time, MatchStatus status) {
        return Objects.equals(newDate, date) && Objects.equals(newTime, time) && newStatus == status;
    }
}
