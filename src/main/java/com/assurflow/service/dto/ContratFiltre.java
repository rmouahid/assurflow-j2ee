package com.assurflow.service.dto;

import com.assurflow.model.StatutContrat;
import java.time.LocalDate;

/**
 * Critères de recherche des contrats (liste de l'agent et de l'admin). Un critère
 * {@code null} est ignoré ; un filtre entièrement vide renvoie tous les contrats.
 *
 * @param texte       cherché dans le numéro du contrat, le numéro client, le nom et le prénom du client
 * @param typeId      type d'assurance
 * @param statut      statut du contrat
 * @param debutApres  date de début au plus tôt (incluse)
 * @param debutAvant  date de début au plus tard (incluse)
 */
public record ContratFiltre(
        String texte,
        Long typeId,
        StatutContrat statut,
        LocalDate debutApres,
        LocalDate debutAvant) {

    /** Filtre sans critère : tous les contrats. */
    public static ContratFiltre vide() {
        return new ContratFiltre(null, null, null, null, null);
    }
}
