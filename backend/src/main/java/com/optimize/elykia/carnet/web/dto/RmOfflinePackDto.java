package com.optimize.elykia.carnet.web.dto;

import com.optimize.elykia.sale.web.dto.CreditFieldControlDto;
import com.optimize.elykia.sale.web.dto.CreditLateDTO;
import com.optimize.elykia.tontine.web.dto.TontineMemberFieldControlDto;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class RmOfflinePackDto {

    private Long planId;
    private LocalDate planDate;
    private Instant generatedAt;
    private RmOfflinePackStatsDto stats;
    private List<RmCommercialRefDto> commercials;
    /** Tous les commerciaux actifs, pour attribuer un mois de carnet encore vide. */
    private List<RmCommercialRefDto> promoters;
    private List<CreditLateDTO> lateCredits;
    /** Crédits au statut en cours du périmètre du plan (à jour ou en retard). */
    private List<CreditLateDTO> inProgressCredits;
    private List<RmPackClientDto> clients;
    /** Dernier contrôle par crédit du pack (nom de champ conservé). */
    private List<CreditFieldControlDto> creditFieldControlsToday;
    private List<RmPackTontineMemberDto> tontineMembers;
    /** Dernier contrôle par membre tontine du pack (nom de champ conservé). */
    private List<TontineMemberFieldControlDto> tontineFieldControlsToday;
    /**
     * Copie du paramètre TONTINE_AUTO_VERIFY_ON_FIELD_CONTROL au moment du téléchargement.
     * Hors ligne, un contrôle de carnet tontine certifie le membre seulement si cette valeur est vraie.
     */
    private Boolean tontineAutoVerifyOnFieldControl;
    /** Édition annuelle en cours, pour inscrire un membre hors ligne (V2-R1). */
    private Long tontineSessionId;
    /** Collecte clôturée : l'inscription exige alors le carnet (RG-43). */
    private Boolean tontineCollectionClosed;
    /** Droit d'entrée à encaisser à l'inscription. */
    private Double tontineStaffFee;
}
