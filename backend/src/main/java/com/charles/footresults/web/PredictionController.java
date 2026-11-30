package com.charles.footresults.web;

import com.charles.footresults.dto.MatchPredictionDto;
import com.charles.footresults.dto.PredictionAccuracyDto;
import com.charles.footresults.service.MatchPredictionService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

    private final MatchPredictionService predictionService;

    public PredictionController(MatchPredictionService predictionService) {
        this.predictionService = predictionService;
    }

    /** GET /api/predictions?competitionIds=1,2 : pronostics des matchs de ces championnats. */
    @GetMapping
    public List<MatchPredictionDto> predictions(@RequestParam List<Long> competitionIds) {
        return predictionService.forCompetitions(competitionIds);
    }

    /** GET /api/predictions/accuracy : taux de reussite des pronostics figes, par championnat. */
    @GetMapping("/accuracy")
    public List<PredictionAccuracyDto> accuracy() {
        return predictionService.accuracy();
    }
}
