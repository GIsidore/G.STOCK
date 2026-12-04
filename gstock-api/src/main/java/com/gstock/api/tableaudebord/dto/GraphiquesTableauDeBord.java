package com.gstock.api.tableaudebord.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** Données de diagrammes calculées côté serveur. Un champ absent signifie « non autorisé ». */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GraphiquesTableauDeBord(
        List<PointGraphique> ventesParJour,
        List<PointGraphique> stockParDepot) {
}
