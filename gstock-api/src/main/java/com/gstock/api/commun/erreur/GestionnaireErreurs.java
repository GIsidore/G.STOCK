package com.gstock.api.commun.erreur;

import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Traduit toute exception en corps { code, message, correlationId, details }, sans technique fuite. */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GestionnaireErreurs extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GestionnaireErreurs.class);

    @ExceptionHandler(ExceptionMetier.class)
    public ResponseEntity<ReponseErreur> traiterMetier(ExceptionMetier exception) {
        CodeErreur code = exception.codeErreur();
        if (code.statut().is5xxServerError()) {
            LOG.error("Erreur metier {} [{}]", code.name(), FiltreCorrelationId.courant(), exception);
        } else {
            LOG.warn("Erreur metier {} [{}] : {}", code.name(), FiltreCorrelationId.courant(), exception.getMessage());
        }
        return ResponseEntity.status(code.statut()).body(ReponseErreur.de(exception, FiltreCorrelationId.courant()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ReponseErreur> traiterIntegrite(DataIntegrityViolationException exception) {
        LOG.warn("Contrainte de base violee [{}]", FiltreCorrelationId.courant(), exception);
        return reponse(CodeErreur.CONFLIT_DONNEES, Map.of());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ReponseErreur> traiterConcurrence(ObjectOptimisticLockingFailureException exception) {
        LOG.warn("Conflit de version [{}]", FiltreCorrelationId.courant(), exception);
        return reponse(CodeErreur.CONFLIT_VERSION, Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ReponseErreur> traiterAccesRefuse(AccessDeniedException exception) {
        LOG.warn("Acces refuse [{}]", FiltreCorrelationId.courant(), exception);
        return reponse(CodeErreur.PERMISSION_REFUSEE, Map.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ReponseErreur> traiterValidation(ConstraintViolationException exception) {
        List<ChampInvalide> champs = exception.getConstraintViolations().stream()
                .map(v -> new ChampInvalide(v.getPropertyPath().toString(), v.getMessage()))
                .sorted(Comparator.comparing(ChampInvalide::champ))
                .toList();
        return reponse(CodeErreur.VALIDATION_ECHEC, detailsAvecChamps(champs));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ReponseErreur> traiterArgumentInvalide(IllegalArgumentException exception) {
        LOG.warn("Argument invalide [{}] : {}", FiltreCorrelationId.courant(), exception.getMessage());
        return reponse(CodeErreur.REQUETE_INVALIDE, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ReponseErreur> traiterInattendu(Exception exception) {
        LOG.error("Erreur inattendue [{}]", FiltreCorrelationId.courant(), exception);
        return reponse(CodeErreur.ERREUR_INTERNE, Map.of());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object corps, HttpHeaders enTetes, HttpStatusCode statut, WebRequest requete) {
        if (exception instanceof MethodArgumentNotValidException invalide) {
            List<ChampInvalide> champs = invalide.getBindingResult().getFieldErrors().stream()
                    .map(e -> new ChampInvalide(e.getField(), e.getDefaultMessage()))
                    .sorted(Comparator.comparing(ChampInvalide::champ))
                    .toList();
            return super.handleExceptionInternal(exception,
                    ReponseErreur.de(CodeErreur.VALIDATION_ECHEC, CodeErreur.VALIDATION_ECHEC.messageModele(),
                            FiltreCorrelationId.courant(), detailsAvecChamps(champs)),
                    enTetes, statut, requete);
        }
        CodeErreur code = codePour(statut);
        return super.handleExceptionInternal(exception,
                ReponseErreur.de(code, code.messageModele(), FiltreCorrelationId.courant(), Map.of()),
                enTetes, statut, requete);
    }

    private CodeErreur codePour(HttpStatusCode statut) {
        return switch (statut.value()) {
            case 400 -> CodeErreur.VALIDATION_ECHEC;
            case 401 -> CodeErreur.SESSION_EXPIREE;
            case 403 -> CodeErreur.PERMISSION_REFUSEE;
            case 404 -> CodeErreur.RESSOURCE_INTROUVABLE;
            case 405 -> CodeErreur.METHODE_NON_AUTORISEE;
            case 409 -> CodeErreur.CONFLIT_DONNEES;
            case 422 -> CodeErreur.VALIDATION_ECHEC;
            default -> statut.value() >= 500 ? CodeErreur.ERREUR_INTERNE : CodeErreur.REQUETE_INVALIDE;
        };
    }

    private Map<String, Object> detailsAvecChamps(List<ChampInvalide> champs) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("champs", champs);
        return details;
    }

    private ResponseEntity<ReponseErreur> reponse(CodeErreur code, Map<String, Object> details) {
        return ResponseEntity.status(code.statut())
                .body(ReponseErreur.de(code, code.messageModele(), FiltreCorrelationId.courant(), details));
    }
}
