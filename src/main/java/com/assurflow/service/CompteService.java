package com.assurflow.service;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.util.Tx;
import java.util.Locale;
import java.util.Optional;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Comptes utilisateurs : inscription d'un client et authentification. Le mot de
 * passe n'est jamais enregistré en clair, seulement son hash BCrypt.
 */
public class CompteService {

    /** Message affiché sous le champ e-mail quand il est déjà pris. */
    public static final String EMAIL_DEJA_UTILISE = "Un compte existe déjà avec cet e-mail.";

    /** Message unique pour un e-mail inconnu et pour un mauvais mot de passe : on ne révèle pas lequel. */
    public static final String IDENTIFIANTS_INCORRECTS = "E-mail ou mot de passe incorrect.";

    /** Message d'un compte dont le mot de passe est bon mais que l'administrateur a désactivé. */
    public static final String COMPTE_DESACTIVE = "Ce compte est désactivé.";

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
            utilisateur.setTelephone(d.telephone() == null || d.telephone().isBlank() ? null : d.telephone().trim());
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

    /** E-mail enregistré en minuscules et sans espaces. */
    static String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
