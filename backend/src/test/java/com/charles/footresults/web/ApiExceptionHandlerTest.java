package com.charles.footresults.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.SQLException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FakeController())
            .setControllerAdvice(handler)
            .build();

    record Payload(@NotBlank String name) {}

    /** Controleur minimal declenchant chaque type d'erreur. */
    @RestController
    static class FakeController {

        @GetMapping("/api/teams/{id}")
        String team(@PathVariable Long id) {
            throw new EntityNotFoundException("Equipe introuvable : " + id);
        }

        @GetMapping("/api/head-to-head")
        String headToHead(@RequestParam Long opponentId) {
            return "ok " + opponentId;
        }

        @PostMapping("/api/teams")
        String create(@Valid @RequestBody Payload payload) {
            return payload.name();
        }

        @GetMapping("/api/db-down")
        String databaseDown() {
            throw new CannotCreateTransactionException("Could not open JPA EntityManager");
        }

        @GetMapping("/api/duplicate")
        String duplicate() {
            throw new DataIntegrityViolationException("insert", new SQLException("duplicate key value (name)=(PSG)"));
        }

        @GetMapping("/api/bug")
        String bug() {
            throw new IllegalStateException("NullPointer cache dans un service");
        }
    }

    @Test
    void entiteIntrouvableDonneUne404AvecLeMessage() throws Exception {
        mvc.perform(get("/api/teams/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Equipe introuvable : 9"));
    }

    @Test
    void requeteInvalideDonneUne400AvecLeMessage() {
        ResponseEntity<Map<String, String>> response = handler.handleBadRequest(
                new IllegalArgumentException("Precise competitionId"), new MockHttpServletRequest("GET", "/api/x"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("error", "Precise competitionId");
    }

    @Test
    void identifiantAuMauvaisFormatDonneUne400Explicite() throws Exception {
        mvc.perform(get("/api/teams/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Parametre id invalide : abc"));
    }

    @Test
    void parametreObligatoireManquantDonneUne400Explicite() throws Exception {
        mvc.perform(get("/api/head-to-head"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Parametre obligatoire manquant : opponentId"));
    }

    @Test
    void corpsInvalideDonneLesChampsEnFaute() throws Exception {
        mvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("Donnees invalides : name ")));
    }

    @Test
    void jsonIllisibleDonneUne400SansTrace() throws Exception {
        mvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON).content("{pas du json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("Corps de requete illisible (JSON invalide ou valeur au mauvais format)."));
    }

    @Test
    void baseIndisponibleDonneUne503() throws Exception {
        mvc.perform(get("/api/db-down"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(ApiExceptionHandler.DATABASE_UNAVAILABLE));
    }

    @Test
    void contrainteDeLaBaseDonneUne409SansDetailSql() throws Exception {
        mvc.perform(get("/api/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error")
                        .value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("duplicate key"))));
    }

    @Test
    void erreurInattendueDonneUne500GeneriqueSansTrace() throws Exception {
        mvc.perform(get("/api/bug"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value(ApiExceptionHandler.INTERNAL_ERROR))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void methodeNonSupporteeGardeSonCode() throws Exception {
        mvc.perform(put("/api/teams/9")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void echecDEcritureDeFichierDonneUne500Expliquee() {
        ResponseEntity<Map<String, String>> response = handler.handleIo(
                new UncheckedIOException("Impossible d'enregistrer le logo", new IOException("disque plein")),
                new MockHttpServletRequest("POST", "/api/teams/9/logo"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().get("error")).startsWith("Impossible d'enregistrer le logo");
    }

    @Test
    void laRequeteEnCauseEstDecritePourLesJournaux() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/teams");
        request.setQueryString("competitionId=3");

        assertThat(ApiExceptionHandler.describe(request)).isEqualTo("GET /api/teams?competitionId=3");
    }
}
