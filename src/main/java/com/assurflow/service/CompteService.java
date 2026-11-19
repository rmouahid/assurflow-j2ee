package com.assurflow.service;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.service.dto.PersonnelDemande;
import com.assurflow.service.dto.ProfilDemande;
import com.assurflow.util.Tx;
import java.util.Locale;
import java.util.Optional;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Comptes utilisateurs : inscription et profil d'un client, authentification, changement
 * de mot de passe. Le mot de passe n'est jamais enregistré en clair, seulement son hash
 * BCrypt.
 */
public class CompteService {

    /** Message affiché sous le champ e-mail quand il est déjà pris. */
    public static final String EMAIL_DEJA_UTILISE = "Un compte existe déjà avec cet e-mail.";

    /** Message unique pour un e-mail inconnu et pour un mauvais mot de passe : on ne révèle pas lequel. */
    public static final String IDENTIFIANTS_INCORRECTS = "E-mail ou mot de passe incorrect.";

    /** Message d'un compte dont le mot de passe est bon mais que l'administrateur a désactivé. */
    public static final String COMPTE_DESACTIVE = "Ce compte est désactivé.";

    /** Message affiché sous le champ « ancien » quand l'ancien mot de passe est faux. */
    public static final String ANCIEN_MOT_DE_PASSE_INCORRECT = "L'ancien mot de passe est incorrect.";

    /** Message quand l'admin essaie de créer autre chose qu'un agent ou un admin. */
    public static final String ROLE_INVALIDE = "Le rôle choisi n'est pas valide.";

    /** Message quand le compte visé n'existe pas. */
    public static final String COMPTE_INTROUVABLE = "Compte introuvable.";

    /** Messages des refus sur son propre compte, et pour le rôle d'un client. */
    public static final String PROPRE_ROLE = "Vous ne pouvez pas modifier votre propre rôle.";
    public static final String PROPRE_COMPTE = "Vous ne pouvez pas désactiver votre propre compte.";
    public static final String ROLE_CLIENT = "Le rôle d'un client ne peut pas être modifié.";

    private static final int COUT_BCRYPT = 10;

    /**
     * Hash comparé quand l'e-mail est inconnu : la vérification dure aussi longtemps
     * que pour un vrai compte, et la durée de la réponse ne révèle pas si l'e-mail existe.
     */
    private static final String HASH_FACTICE = BCrypt.hashpw("mot-de-passe-factice", BCrypt.gensalt(COUT_BCRYPT));

    private final UtilisateurDao utilisateurDao;
    private final ClientDao clientDao;

    public CompteService() {
        this(new UtilisateurDao(), new ClientDao());
    }

    CompteService(UtilisateurDao utilisateurDao, ClientDao clientDao) {
        this.utilisateurDao = utilisateurDao;
        this.clientDao = clientDao;
    }

    /** Indique si un compte existe déjà avec cet e-mail, quelle que soit la casse. */
    public boolean emailExiste(String email) {
        return utilisateurDao.existsByEmail(email);
    }

    /**
     * Crée l'utilisateur (rôle {@code CLIENT}, actif) et son profil client avec un
     * nouveau numéro {@code CLI-…}. La demande doit avoir été validée.
     *
     * @throws RegleMetierException si l'e-mail est déjà utilisé (deux inscriptions simultanées)
     */
    public Client inscrireClient(InscriptionDemande d) {
        return Tx.call(em -> {
            String email = normaliserEmail(d.email());
            if (utilisateurDao.existsByEmail(email)) {
                throw new RegleMetierException(EMAIL_DEJA_UTILISE);
            }

            Utilisateur utilisateur = new Utilisateur();
            utilisateur.setEmail(email);
            utilisateur.setMotDePasseHash(BCrypt.hashpw(d.motDePasse(), BCrypt.gensalt(COUT_BCRYPT)));
            utilisateur.setNom(d.nom().trim());
            utilisateur.setPrenom(d.prenom().trim());
            utilisateur.setTelephone(telephoneOuNull(d.telephone()));
            utilisateur.setRole(Role.CLIENT);
            utilisateur.setActif(true);
            utilisateurDao.save(utilisateur);

            Client client = new Client();
            client.setUtilisateur(utilisateur);
            client.setNumeroClient(clientDao.nextNumero());
            client.setAdresse(d.adresse().trim());
            client.setCodePostal(d.codePostal().trim());
            client.setVille(d.ville().trim());
            client.setDateNaissance(d.dateNaissance());
            return clientDao.save(client);
        });
    }

    /**
     * Crée un compte agent ou administrateur, actif, à la demande d'un admin. La demande
     * doit avoir été validée.
     *
     * @throws RegleMetierException si le rôle n'est ni AGENT ni ADMIN, ou si l'e-mail est déjà pris
     */
    public Utilisateur creerPersonnel(PersonnelDemande d) {
        if (d.role() != Role.AGENT && d.role() != Role.ADMIN) {
            throw new RegleMetierException(ROLE_INVALIDE);
        }
        return Tx.call(em -> {
            String email = normaliserEmail(d.email());
            if (utilisateurDao.existsByEmail(email)) {
                throw new RegleMetierException(EMAIL_DEJA_UTILISE);
            }
            Utilisateur utilisateur = new Utilisateur();
            utilisateur.setEmail(email);
            utilisateur.setMotDePasseHash(BCrypt.hashpw(d.motDePasse(), BCrypt.gensalt(COUT_BCRYPT)));
            utilisateur.setNom(d.nom().trim());
            utilisateur.setPrenom(d.prenom().trim());
            utilisateur.setTelephone(telephoneOuNull(d.telephone()));
            utilisateur.setRole(d.role());
            utilisateur.setActif(true);
            utilisateurDao.save(utilisateur);
            return utilisateur;
        });
    }

    /**
     * Fait passer un compte d'agent à admin ou l'inverse. Un client garde son rôle (il a un
     * profil client) et un admin ne peut pas changer le sien.
     *
     * @throws RegleMetierException si {@code adminId == cibleId}, si le nouveau rôle n'est ni
     *         AGENT ni ADMIN, si le compte est un client ou s'il n'existe pas
     */
    public void changerRole(Long adminId, Long cibleId, Role nouveau) {
        if (adminId != null && adminId.equals(cibleId)) {
            throw new RegleMetierException(PROPRE_ROLE);
        }
        if (nouveau != Role.AGENT && nouveau != Role.ADMIN) {
            throw new RegleMetierException(ROLE_INVALIDE);
        }
        Tx.run(em -> {
            Utilisateur cible = utilisateurDao.findById(cibleId)
                    .orElseThrow(() -> new RegleMetierException(COMPTE_INTROUVABLE));
            if (cible.getRole() == Role.CLIENT) {
                throw new RegleMetierException(ROLE_CLIENT);
            }
            cible.setRole(nouveau);
            utilisateurDao.save(cible);
        });
    }

    /**
     * Active ou désactive un compte ; un compte désactivé ne peut plus se connecter
     * (voir {@link #authentifier}). Un admin ne peut pas toucher à son propre compte.
     *
     * @throws RegleMetierException si {@code adminId == cibleId} ou si le compte n'existe pas
     */
    public void changerEtat(Long adminId, Long cibleId, boolean actif) {
        if (adminId != null && adminId.equals(cibleId)) {
            throw new RegleMetierException(PROPRE_COMPTE);
        }
        Tx.run(em -> {
            Utilisateur cible = utilisateurDao.findById(cibleId)
                    .orElseThrow(() -> new RegleMetierException(COMPTE_INTROUVABLE));
            cible.setActif(actif);
            utilisateurDao.save(cible);
        });
    }

    /**
     * Vérifie l'e-mail et le mot de passe d'une connexion et renvoie l'utilisateur.
     * L'e-mail est comparé sans tenir compte de la casse.
     *
     * @throws RegleMetierException {@link #IDENTIFIANTS_INCORRECTS} si l'e-mail est inconnu ou le
     *                              mot de passe faux (même message dans les deux cas) ;
     *                              {@link #COMPTE_DESACTIVE} si le mot de passe est bon mais le compte inactif
     */
    public Utilisateur authentifier(String email, String motDePasse) {
        Optional<Utilisateur> trouve = utilisateurDao.findByEmail(email);
        String hash = trouve.map(Utilisateur::getMotDePasseHash).orElse(HASH_FACTICE);
        boolean motDePasseBon = motDePasse != null && BCrypt.checkpw(motDePasse, hash);
        if (trouve.isEmpty() || !motDePasseBon) {
            throw new RegleMetierException(IDENTIFIANTS_INCORRECTS);
        }
        Utilisateur utilisateur = trouve.get();
        if (!utilisateur.isActif()) {
            throw new RegleMetierException(COMPTE_DESACTIVE);
        }
        return utilisateur;
    }

    /** Renvoie l'identifiant du profil client de {@code utilisateur}, ou {@code null} s'il n'est pas client. */
    public Long clientIdDe(Utilisateur utilisateur) {
        if (utilisateur.getRole() != Role.CLIENT) {
            return null;
        }
        return clientDao.findByUtilisateurId(utilisateur.getId()).map(Client::getId).orElse(null);
    }

    /** Renvoie le profil du client d'identifiant {@code clientId}, avec son utilisateur accessible. */
    public Optional<Client> profilDuClient(Long clientId) {
        return clientDao.findById(clientId);
    }

    /**
     * Met à jour les informations personnelles d'un client : nom, prénom et téléphone de son
     * compte, adresse, code postal, ville et date de naissance de son profil. <b>L'e-mail, le mot
     * de passe, le rôle et le numéro client ne changent jamais ici.</b> La demande doit avoir été validée.
     *
     * @param clientId identifiant du client, pris dans la session et jamais dans la requête
     * @return le client mis à jour
     * @throws RegleMetierException si le client n'existe pas
     */
    public Client modifierProfil(Long clientId, ProfilDemande d) {
        return Tx.call(em -> {
            Client client = clientDao.findById(clientId)
                    .orElseThrow(() -> new RegleMetierException("Profil client introuvable."));
            Utilisateur utilisateur = client.getUtilisateur();
            utilisateur.setNom(d.nom().trim());
            utilisateur.setPrenom(d.prenom().trim());
            utilisateur.setTelephone(telephoneOuNull(d.telephone()));
            client.setAdresse(d.adresse().trim());
            client.setCodePostal(d.codePostal().trim());
            client.setVille(d.ville().trim());
            client.setDateNaissance(d.dateNaissance());
            utilisateurDao.save(utilisateur);
            return clientDao.save(client);
        });
    }

    /**
     * Change le mot de passe d'un utilisateur après avoir vérifié l'ancien. Seul le hash
     * BCrypt du nouveau mot de passe est enregistré. Les saisies doivent avoir été validées.
     *
     * @param utilisateurId identifiant de l'utilisateur, pris dans la session et jamais dans la requête
     * @throws RegleMetierException {@link #ANCIEN_MOT_DE_PASSE_INCORRECT} si l'ancien mot de passe
     *         est faux ; « Compte introuvable. » si l'utilisateur n'existe pas
     */
    public void changerMotDePasse(Long utilisateurId, String ancien, String nouveau) {
        Tx.run(em -> {
            Utilisateur utilisateur = utilisateurDao.findById(utilisateurId)
                    .orElseThrow(() -> new RegleMetierException("Compte introuvable."));
            if (ancien == null || !BCrypt.checkpw(ancien, utilisateur.getMotDePasseHash())) {
                throw new RegleMetierException(ANCIEN_MOT_DE_PASSE_INCORRECT);
            }
            utilisateur.setMotDePasseHash(BCrypt.hashpw(nouveau, BCrypt.gensalt(COUT_BCRYPT)));
            utilisateurDao.save(utilisateur);
        });
    }

    /** Téléphone sans espaces autour ; vide devient {@code null}. */
    private static String telephoneOuNull(String telephone) {
        return telephone == null || telephone.isBlank() ? null : telephone.trim();
    }

    /** E-mail enregistré en minuscules et sans espaces. */
    static String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
