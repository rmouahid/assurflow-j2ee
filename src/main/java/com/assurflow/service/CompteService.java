package com.assurflow.service;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.util.Tx;
import java.util.Locale;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Comptes utilisateurs : inscription d'un client. Le mot de passe n'est jamais
 * enregistré en clair, seulement son hash BCrypt.
 */
public class CompteService {

    /** Message affiché sous le champ e-mail quand il est déjà pris. */
    public static final String EMAIL_DEJA_UTILISE = "Un compte existe déjà avec cet e-mail.";

    private static final int COUT_BCRYPT = 10;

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

    /** E-mail enregistré en minuscules et sans espaces. */
    static String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
