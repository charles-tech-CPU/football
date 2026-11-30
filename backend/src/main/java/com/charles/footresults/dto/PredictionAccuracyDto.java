package com.charles.footresults.dto;

/**
 * Taux de reussite des pronostics figes d'un championnat (cf. MatchPredictionService) :
 * evaluated = matchs joues pronostiques, correct = issue la plus probable trouvee.
 * averageProbability : probabilite moyenne donnee au resultat reel (0 a 1), plus fine que le
 * taux de reussite (un nul n'est presque jamais l'issue la plus probable).
 */
public record PredictionAccuracyDto(
        Long competitionId,
        String competitionName,
        String country,
        int season,
        int evaluated,
        int correct,
        double rate,
        double averageProbability) {}
