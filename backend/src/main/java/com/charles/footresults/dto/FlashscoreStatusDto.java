package com.charles.footresults.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Ecran FlashScore : dernier import, son journal et les changements a valider. */
public record FlashscoreStatusDto(boolean running, Run lastRun, List<LogLine> logs, List<Proposal> proposals) {

    public record Run(
            Long id,
            LocalDateTime startedAt,
            LocalDateTime finishedAt,
            String status,
            int pagesOk,
            int pagesFailed,
            int updated,
            int created,
            int proposed) {}

    /** kind : UPDATED, CREATED, PROPOSED, UNKNOWN_TEAM, NOT_CREATED, PAGE_ERROR, INFO. */
    public record LogLine(
            Long id,
            String kind,
            Long competitionId,
            String competitionName,
            String competitionCountry,
            Long matchId,
            String flashscoreId,
            String flashscoreName,
            /** Club deja associe depuis (club non reconnu resolu) ; null sinon. */
            String linkedTeamName,
            String message) {}

    public record Proposal(
            Long id,
            Long matchId,
            Long competitionId,
            String competitionName,
            String roundLabel,
            String team1Name,
            String team2Name,
            LocalDate oldDate,
            LocalTime oldTime,
            String oldStatus,
            LocalDate newDate,
            LocalTime newTime,
            String newStatus) {}
}
