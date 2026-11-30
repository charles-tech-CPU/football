package com.charles.footresults.web;

import com.charles.footresults.dto.FlashscoreStatusDto;
import com.charles.footresults.dto.FlashscoreTeamLinkDto;
import com.charles.footresults.service.flashscore.FlashscoreImportService;
import com.charles.footresults.service.flashscore.FlashscoreReviewService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ecran FlashScore. Aucun de ces appels ne lit FlashScore, sauf POST /run (lancement manuel de
 * l'import, en arriere-plan).
 */
@RestController
@RequestMapping("/api/flashscore")
public class FlashscoreController {

    private final FlashscoreReviewService reviewService;
    private final FlashscoreImportService importService;

    public FlashscoreController(FlashscoreReviewService reviewService, FlashscoreImportService importService) {
        this.reviewService = reviewService;
        this.importService = importService;
    }

    @GetMapping
    public FlashscoreStatusDto status() {
        return reviewService.status();
    }

    /** Lance l'import maintenant (202), ou 409 s'il tourne deja. */
    @PostMapping("/run")
    public ResponseEntity<Map<String, String>> run() {
        if (!importService.startInBackground()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Un import est deja en cours"));
        }
        return ResponseEntity.accepted().body(Map.of("status", "started"));
    }

    @PostMapping("/proposals/{id}/apply")
    public void apply(@PathVariable Long id) {
        reviewService.apply(id);
    }

    @PostMapping("/proposals/{id}/reject")
    public void reject(@PathVariable Long id) {
        reviewService.reject(id);
    }

    @PostMapping("/proposals/apply-all")
    public Map<String, Integer> applyAll() {
        return Map.of("applied", reviewService.applyAll());
    }

    @PostMapping("/team-links")
    public void linkTeam(@Valid @RequestBody FlashscoreTeamLinkDto dto) {
        reviewService.linkTeam(dto);
    }
}
