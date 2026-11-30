package com.charles.footresults.service;

import com.charles.footresults.service.flashscore.FlashscoreImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Taches de nuit, chaque jour a 1h heure de Paris : import des dates / horaires / reports depuis
 * FlashScore, puis pronostics des matchs du jour figes avant qu'ils ne soient joues (apres
 * l'import, pour tenir compte des reports). Une tache en echec est journalisee sans empecher la
 * suivante.
 */
@Component
public class NightlyJobs {

    private static final Logger LOG = LoggerFactory.getLogger(NightlyJobs.class);

    private final FlashscoreImportService flashscoreImportService;
    private final MatchPredictionService predictionService;

    public NightlyJobs(FlashscoreImportService flashscoreImportService, MatchPredictionService predictionService) {
        this.flashscoreImportService = flashscoreImportService;
        this.predictionService = predictionService;
    }

    @Scheduled(cron = "0 0 1 * * *", zone = "Europe/Paris")
    public void run() {
        try {
            flashscoreImportService.runImport();
        } catch (RuntimeException e) {
            LOG.error("Echec de l'import FlashScore", e);
        }
        try {
            LOG.info("Pronostics figes cette nuit : {}", predictionService.freezeAll());
        } catch (RuntimeException e) {
            LOG.error("Echec du gel des pronostics", e);
        }
    }
}
