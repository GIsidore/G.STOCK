package com.gstock.api.ventes.dto;

import java.util.UUID;

/** RG-CRD-002 : exposition au crédit et avances affichées sans être déduites. */
public record ExpositionReponse(UUID clientId, String exposition, String plafond, String avances) {
}
