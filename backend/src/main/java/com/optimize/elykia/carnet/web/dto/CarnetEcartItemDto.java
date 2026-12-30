package com.optimize.elykia.carnet.web.dto;

import com.optimize.elykia.shared.carnet.CarnetEcartDirection;
import com.optimize.elykia.shared.carnet.CarnetEcartDomain;
import com.optimize.elykia.shared.carnet.CarnetEcartStatus;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Value
@Builder
public class CarnetEcartItemDto {
    String key;
    CarnetEcartDomain domain;
    Long controlId;
    /** Identifiant de la décision (acceptée / rejetée / revenue) ; null si encore en attente. */
    Long decisionId;
    String commercialUsername;
    String clientName;
    String subjectReference;
    LocalDateTime observedAt;
    /** Auteur du contrôle (chef de recouvrement le plus souvent). */
    String observedBy;
    double systemAmount;
    double notebookAmount;
    double differenceAmount;
    CarnetEcartDirection direction;
    CarnetEcartStatus status;
    double acceptableAmount;
    double pendingInverseAmount;
    boolean commercialKnown;
    List<CarnetEcartMonthDto> months;
    /**
     * Date d'adhésion qui sera appliquée à l'acceptation lorsque des mois positifs
     * sont antérieurs au début de participation. Null si aucun recul n'est nécessaire.
     */
    LocalDate adhesionWillMoveTo;
    String rejectionNote;
    boolean escalated;
    LocalDateTime escalatedAt;
    String escalatedBy;
    String escalationNote;
}
