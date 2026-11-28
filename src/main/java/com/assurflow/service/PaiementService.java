package com.assurflow.service;

import com.assurflow.dao.PaiementDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.ModePaiement;
import com.assurflow.model.Paiement;
import com.assurflow.model.StatutPaiement;
import com.assurflow.util.Tx;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Échéances de paiement d'un contrat (document de conception, sections 7.5 et 15).
 * La prime est répartie en 12, 4 ou 1 échéance(s) selon la fréquence : montant =
 * prime / nombre, arrondi au centime inférieur, et le reste de l'arrondi sur la
 * dernière échéance, pour que la somme des échéances soit exactement la prime.
 * La première échéance est à {@code dateDebut}, les suivantes tous les 1, 3 ou 12 mois.
 *
 * <p>Chaque méthode s'exécute dans {@code Tx.call} : appelée depuis une autre
 * transaction (l'activation d'un contrat, par exemple), elle la rejoint.
 */
public class PaiementService {

    private final PaiementDao paiementDao;

    public PaiementService() {
        this(new PaiementDao());
    }

    PaiementService(PaiementDao paiementDao) {
        this.paiementDao = paiementDao;
    }

    /** Indicateurs et listes de la page des paiements, pour le même périmètre de contrats. */
    public record ResumeClient(BigDecimal totalPayeAnnee, BigDecimal montantEnAttente,
                               LocalDate prochaineEcheance, int nombreEnRetard,
                               List<Paiement> prochainesEcheances, List<Paiement> enRetard,
                               List<Paiement> payes, List<Paiement> historique) {
    }

    public ResumeClient resumeClient(Long clientId) {
        return resumeClient(clientId, null);
    }

    /** Limite le résumé aux échéances du contrat demandé, parmi les contrats du client. */
    public ResumeClient resumeClient(Long clientId, Long contratId) {
        return resumeClient(clientId, contratId, LocalDate.now());
    }

    ResumeClient resumeClient(Long clientId, Long contratId, LocalDate aujourdhui) {
        List<Paiement> paiements = paiementDao.findByClient(clientId);
        if (contratId != null) {
            paiements = paiements.stream()
                    .filter(p -> contratId.equals(p.getContrat().getId()))
                    .toList();
        }

        BigDecimal totalPayeAnnee = BigDecimal.ZERO;
        BigDecimal montantEnAttente = BigDecimal.ZERO;
        List<Paiement> prochainesEcheances = new ArrayList<>();
        List<Paiement> enRetard = new ArrayList<>();
        List<Paiement> payes = new ArrayList<>();
        for (Paiement paiement : paiements) {
            if (paiement.getStatut() == StatutPaiement.PAYE) {
                payes.add(paiement);
                LocalDate datePaiement = paiement.getDatePaiement();
                if (datePaiement != null && datePaiement.getYear() == aujourdhui.getYear()) {
                    totalPayeAnnee = totalPayeAnnee.add(paiement.getMontant());
                }
            } else if (paiement.getStatut() == StatutPaiement.EN_ATTENTE) {
                montantEnAttente = montantEnAttente.add(paiement.getMontant());
                if (paiement.estEnRetardLe(aujourdhui)) {
                    enRetard.add(paiement);
                } else {
                    prochainesEcheances.add(paiement);
                }
            }
        }

        payes.sort(Comparator.comparing(Paiement::getDatePaiement,
                Comparator.nullsLast(Comparator.reverseOrder())));
        // Le DAO fournit les paiements par date d'échéance croissante.
        LocalDate prochaine = prochainesEcheances.isEmpty() ? null : prochainesEcheances.getFirst().getDateEcheance();
        return new ResumeClient(totalPayeAnnee, montantEnAttente, prochaine, enRetard.size(),
                List.copyOf(prochainesEcheances), List.copyOf(enRetard), List.copyOf(payes),
                List.copyOf(paiements.reversed()));
    }

    /**
     * Crée les échéances {@code EN_ATTENTE} du contrat. Ne crée rien si le contrat
     * a déjà des échéances en attente (activation appelée deux fois, par exemple).
     *
     * @return les échéances créées, vide si aucune
     */
    public List<Paiement> genererEcheances(Contrat c) {
        return Tx.call(em -> {
            if (!echeancesEnAttente(paiementDao.findByContrat(c.getId())).isEmpty()) {
                return List.of();
            }
            return creerEcheances(c, datesDuContrat(c), c.getPrime());
        });
    }

    /**
     * Supprime les échéances {@code EN_ATTENTE} et recrée les échéances restantes,
     * pour le montant restant dû (prime − déjà payé), aux dates du contrat qui ne
     * sont pas encore passées. S'il ne reste aucune date mais un montant dû, une
     * seule échéance est créée à la date du jour. Utilisé quand la prime change.
     *
     * @return les échéances recréées, vide s'il ne reste rien à payer
     */
    public List<Paiement> regenererEcheances(Contrat c) {
        return regenererEcheances(c, LocalDate.now());
    }

    List<Paiement> regenererEcheances(Contrat c, LocalDate aujourdhui) {
        return Tx.call(em -> {
            List<Paiement> paiements = paiementDao.findByContratPourModification(c.getId());
            BigDecimal dejaPaye = BigDecimal.ZERO;
            for (Paiement p : paiements) {
                if (p.getStatut() == StatutPaiement.EN_ATTENTE) {
                    paiementDao.delete(p);
                } else if (p.getStatut() == StatutPaiement.PAYE) {
                    dejaPaye = dejaPaye.add(p.getMontant());
                }
            }
            BigDecimal restant = c.getPrime().subtract(dejaPaye);
            if (restant.signum() <= 0) {
                return List.of();
            }
            List<LocalDate> dates = new ArrayList<>();
            for (LocalDate date : datesDuContrat(c)) {
                if (!date.isBefore(aujourdhui)) {
                    dates.add(date);
                }
            }
            if (dates.isEmpty()) {
                dates.add(aujourdhui);
            }
            return creerEcheances(c, dates, restant);
        });
    }

    /** Passe les échéances {@code EN_ATTENTE} du contrat en {@code ANNULE} (résiliation). */
    public void annulerEcheancesEnAttente(Contrat c) {
        Tx.run(em -> {
            List<Paiement> paiements = paiementDao.findByContratPourModification(c.getId());
            for (Paiement p : echeancesEnAttente(paiements)) {
                p.setStatut(StatutPaiement.ANNULE);
                paiementDao.save(p);
            }
        });
    }

    /**
     * Passe en {@code ANNULE} les échéances {@code EN_ATTENTE} du contrat dont la date est
     * après {@code date} (fin du contrat, à son expiration) ; les autres ne changent pas.
     */
    public void annulerEcheancesApres(Contrat c, LocalDate date) {
        Tx.run(em -> {
            for (Paiement p : echeancesEnAttente(paiementDao.findByContratPourModification(c.getId()))) {
                if (p.getDateEcheance().isAfter(date)) {
                    p.setStatut(StatutPaiement.ANNULE);
                    paiementDao.save(p);
                }
            }
        });
    }

    /**
     * Répartit {@code montant} sur les dates : chaque échéance vaut montant / nombre
     * arrondi au centime inférieur, et la dernière reçoit le reste.
     */
    static List<BigDecimal> repartir(BigDecimal montant, int nombre) {
        BigDecimal part = montant.divide(BigDecimal.valueOf(nombre), 2, RoundingMode.DOWN);
        List<BigDecimal> montants = new ArrayList<>();
        for (int i = 0; i < nombre - 1; i++) {
            montants.add(part);
        }
        BigDecimal derniere = montant.subtract(part.multiply(BigDecimal.valueOf(nombre - 1)));
        montants.add(derniere.setScale(2, RoundingMode.UNNECESSARY));
        return montants;
    }

    /**
     * Dates des échéances sur un an : {@code dateDebut}, puis tous les 1, 3 ou 12 mois.
     * Chaque date est calculée depuis {@code dateDebut} (et non depuis la précédente),
     * pour qu'un contrat commencé le 31 garde le dernier jour du mois.
     */
    static List<LocalDate> datesDuContrat(Contrat c) {
        int nombre = c.getFrequencePaiement().echeancesParAn();
        int moisEntreEcheances = 12 / nombre;
        List<LocalDate> dates = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            dates.add(c.getDateDebut().plusMonths((long) i * moisEntreEcheances));
        }
        return dates;
    }

    /**
     * Crée une échéance par date. Une échéance qui vaudrait 0,00 € (prime de quelques
     * centimes) n'est pas créée : la table exige {@code montant > 0}, et la somme des
     * échéances reste égale au montant.
     */
    private List<Paiement> creerEcheances(Contrat c, List<LocalDate> dates, BigDecimal montant) {
        List<BigDecimal> montants = repartir(montant, dates.size());
        List<Paiement> echeances = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) {
            if (montants.get(i).signum() <= 0) {
                continue;
            }
            Paiement p = new Paiement();
            p.setReference(paiementDao.nextReference());
            p.setContrat(c);
            p.setMontant(montants.get(i));
            p.setDateEcheance(dates.get(i));
            p.setStatut(StatutPaiement.EN_ATTENTE);
            echeances.add(paiementDao.save(p));
        }
        return echeances;
    }

    /** Enregistre la date et le mode d'un règlement sur une échéance en attente. */
    public void enregistrer(Long paiementId, LocalDate datePaiement, ModePaiement mode) {
        if (paiementId == null || paiementId <= 0) {
            throw new RegleMetierException("Échéance introuvable.");
        }
        if (datePaiement == null) {
            throw new RegleMetierException("Indiquez une date de paiement valide.");
        }
        if (datePaiement.isAfter(LocalDate.now())) {
            throw new RegleMetierException("La date de paiement ne peut pas être dans le futur.");
        }
        if (mode == null) {
            throw new RegleMetierException("Choisissez un mode de paiement.");
        }

        Tx.run(em -> {
            Paiement paiement = paiementDao.findPourEnregistrement(paiementId)
                    .orElseThrow(() -> new RegleMetierException("Échéance introuvable."));
            if (paiement.getStatut() != StatutPaiement.EN_ATTENTE) {
                throw new RegleMetierException("Cette échéance n'est pas en attente.");
            }
            paiement.setDatePaiement(datePaiement);
            paiement.setModePaiement(mode);
            paiement.setStatut(StatutPaiement.PAYE);
        });
    }

    private static List<Paiement> echeancesEnAttente(List<Paiement> paiements) {
        return paiements.stream().filter(p -> p.getStatut() == StatutPaiement.EN_ATTENTE).toList();
    }
}
