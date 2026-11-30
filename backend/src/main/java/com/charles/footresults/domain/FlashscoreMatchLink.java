package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Match FlashScore associe a un match de l'appli, avec les dernieres valeurs posees par l'import
 * (cf. V141) : un match qui a encore ces valeurs n'a pas ete retouche a la main.
 */
@Entity
@Table(name = "flashscore_match")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreMatchLink {

    @Id
    @Column(name = "flashscore_id", length = 16)
    private String flashscoreId;

    @OneToOne(optional = false)
    @JoinColumn(name = "match_id", nullable = false, unique = true)
    private Match match;

    @Column(name = "synced_date")
    private LocalDate syncedDate;

    @Column(name = "synced_time")
    private LocalTime syncedTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "synced_status", length = 20)
    private MatchStatus syncedStatus;

    /** Le match a-t-il encore les valeurs posees par le dernier import ? */
    public boolean untouchedSinceSync() {
        return syncedStatus != null
                && syncedStatus == match.getStatus()
                && Objects.equals(syncedDate, match.getDate())
                && Objects.equals(syncedTime, match.getTime());
    }

    public void markSynced() {
        syncedDate = match.getDate();
        syncedTime = match.getTime();
        syncedStatus = match.getStatus();
    }
}
