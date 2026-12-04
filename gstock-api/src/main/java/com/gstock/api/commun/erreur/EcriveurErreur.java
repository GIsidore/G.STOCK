package com.gstock.api.commun.erreur;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Ecrit une erreur au meme format depuis un filtre (hors DispatcherServlet). */
@Component
public class EcriveurErreur {

    private final ObjectMapper objectMapper;

    public EcriveurErreur(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void ecrire(HttpServletResponse reponse, ExceptionMetier exception) throws IOException {
        ReponseErreur corps = ReponseErreur.de(exception, FiltreCorrelationId.courant());
        reponse.setStatus(exception.codeErreur().statut().value());
        reponse.setContentType(MediaType.APPLICATION_JSON_VALUE);
        reponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(reponse.getOutputStream(), corps);
    }
}
