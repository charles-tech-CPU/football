package com.charles.footresults.web;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Erreurs de l'API : toujours un JSON {"error": "message lisible"} avec un code HTTP precis,
 * jamais de trace renvoyee au client. Les erreurs attendues (4xx) sont tracees en une ligne,
 * les pannes (base indisponible, erreur inattendue) avec leur pile, et toujours avec la requete
 * en cause (methode, chemin, parametres).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    static final String DATABASE_UNAVAILABLE =
            "Base de donnees indisponible ou trop lente a repondre : reessaie dans un instant.";
    static final String INTERNAL_ERROR = "Erreur interne du serveur : le detail est dans les journaux du backend.";

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(EntityNotFoundException ex, HttpServletRequest request) {
        return expected(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(
            IllegalArgumentException ex, HttpServletRequest request) {
        return expected(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    /** Corps @Valid refuse : chaque champ en faute avec sa raison. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleInvalidBody(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        String fields = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining(", "));
        return expected(
                HttpStatus.BAD_REQUEST,
                "Donnees invalides : " + (fields.isEmpty() ? "requete refusee" : fields),
                request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return expected(
                HttpStatus.BAD_REQUEST,
                "Corps de requete illisible (JSON invalide ou valeur au mauvais format).",
                request);
    }

    /** Ex. /api/teams/abc ou ?competitionId=x : parametre au mauvais format. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return expected(HttpStatus.BAD_REQUEST, "Parametre " + ex.getName() + " invalide : " + ex.getValue(), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParameter(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return expected(HttpStatus.BAD_REQUEST, "Parametre obligatoire manquant : " + ex.getParameterName(), request);
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingPart(
            MissingServletRequestPartException ex, HttpServletRequest request) {
        return expected(HttpStatus.BAD_REQUEST, "Fichier manquant : " + ex.getRequestPartName(), request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(
            MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return expected(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux (2 Mo maximum).", request);
    }

    /** Contrainte de la base (doublon, ligne encore referencee...) : 409 plutot qu'une 500. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleConflict(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        LOG.warn(
                "{} -> 409 contrainte d'integrite : {}",
                describe(request),
                ex.getMostSpecificCause().getMessage());
        return body(HttpStatus.CONFLICT, "Operation refusee par la base : doublon ou donnee encore utilisee ailleurs.");
    }

    /** Connexion a la base impossible ou requete trop longue. */
    @ExceptionHandler({
        CannotCreateTransactionException.class,
        DataAccessResourceFailureException.class,
        QueryTimeoutException.class
    })
    public ResponseEntity<Map<String, String>> handleDatabaseUnavailable(Exception ex, HttpServletRequest request) {
        LOG.error("{} -> 503 base de donnees indisponible", describe(request), ex);
        return body(HttpStatus.SERVICE_UNAVAILABLE, DATABASE_UNAVAILABLE);
    }

    /** Ecriture de fichier en echec (blason) : message du service, cause dans les journaux. */
    @ExceptionHandler(UncheckedIOException.class)
    public ResponseEntity<Map<String, String>> handleIo(UncheckedIOException ex, HttpServletRequest request) {
        LOG.error("{} -> 500 erreur d'entree/sortie", describe(request), ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage() + " (erreur d'ecriture sur le serveur).");
    }

    /**
     * Le reste : les erreurs de Spring MVC gardent leur code (404 route inconnue, 405 methode...),
     * toute autre exception devient une 500 au message generique, tracee avec sa pile.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(Exception ex, HttpServletRequest request) {
        if (ex instanceof ErrorResponse framework) {
            HttpStatusCode status = framework.getStatusCode();
            String detail = framework.getBody().getDetail();
            LOG.warn("{} -> {} {}", describe(request), status.value(), detail);
            return ResponseEntity.status(status).body(Map.of("error", detail == null ? "Requete refusee" : detail));
        }
        LOG.error("{} -> 500 erreur inattendue", describe(request), ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR);
    }

    private static ResponseEntity<Map<String, String>> expected(
            HttpStatus status, String message, HttpServletRequest request) {
        LOG.warn("{} -> {} {}", describe(request), status.value(), message);
        return body(status, message);
    }

    private static ResponseEntity<Map<String, String>> body(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(Map.of("error", message == null ? status.getReasonPhrase() : message));
    }

    /** "GET /api/teams?competitionId=3" : la requete en cause, pour les journaux. */
    static String describe(HttpServletRequest request) {
        String query = request.getQueryString();
        return request.getMethod() + " " + request.getRequestURI() + (query == null ? "" : "?" + query);
    }
}
