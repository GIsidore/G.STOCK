package com.gstock.api.commun.idempotence;

import tools.jackson.databind.ObjectMapper;
import com.gstock.api.commun.erreur.ChampInvalide;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Applied a une methode @Idempotent. Les acces a la base se font dans leurs propres transactions :
 * une reservation n'est pas annulee par le rollback de l'operation metier, mais elle est liberee
 * explicitement quand celle-ci echoue, pour permettre un renvoi avec la meme cle.
 */
@Aspect
@Component
public class AspectIdempotence {

    public static final String EN_TETE = "Idempotency-Key";

    private final ServiceIdempotence service;
    private final ObjectMapper objectMapper;

    public AspectIdempotence(ServiceIdempotence service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(com.gstock.api.commun.idempotence.Idempotent)")
    public Object autour(ProceedingJoinPoint point) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributs)) {
            return point.proceed();
        }
        String cle = attributs.getRequest().getHeader(EN_TETE);
        if (cle == null || cle.isBlank()) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC, Map.of(
                    "champs", List.of(new ChampInvalide(EN_TETE, "L'en-tête Idempotency-Key est obligatoire."))));
        }
        MethodSignature signature = (MethodSignature) point.getSignature();
        String empreinte = service.empreinte(signature.toLongString(), point.getArgs());
        Optional<String> precedent = service.reserver(cle, empreinte);
        if (precedent.isPresent()) {
            return objectMapper.readValue(precedent.get(), signature.getMethod().getReturnType());
        }
        try {
            Object resultat = point.proceed();
            service.enregistrerReponse(cle, objectMapper.writeValueAsString(resultat));
            return resultat;
        } catch (Throwable echec) {
            service.abandonner(cle);
            throw echec;
        }
    }
}
