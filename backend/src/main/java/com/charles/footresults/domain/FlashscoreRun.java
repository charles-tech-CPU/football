package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Une execution de l'import FlashScore (cf. V141). status : RUNNING, SUCCESS, PARTIAL, FAILED. */
@Entity
@Table(name = "flashscore_run")
@Getter
@Setter
@NoArgsConstructor
public class FlashscoreRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "pages_ok", nullable = false)
    private int pagesOk;

    @Column(name = "pages_failed", nullable = false)
    private int pagesFailed;

    @Column(nullable = false)
    private int updated;

    @Column(nullable = false)
    private int created;

    @Column(nullable = false)
    private int proposed;
}
