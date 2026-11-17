package com.assurflow.service;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.service.dto.ProfilDemande;
import com.assurflow.util.Tx;
import java.util.Locale;
import java.util.Optional;
import org.mindrot.jbcrypt.BCrypt;


public class CompteService {

   
    public static final String EMAIL_DEJA_UTILISE = "Un compte existe déjà avec cet e-mail.";
    public static final String IDENTIFIANTS_INCORRECTS = "E-mail ou mot de passe incorrect."; 
    public static final String COMPTE_DESACTIVE = "Ce compte est désactivé."; 
    public static final String ANCIEN_MOT_DE_PASSE_INCORRECT = "L'ancien mot de passe est incorrect.";
    private static final int COUT_BCRYPT = 10;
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

    
    public boolean emailExiste(String email) {
        return utilisateurDao.existsByEmail(email);
    }

    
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

    
    public Long clientIdDe(Utilisateur utilisateur) {
        if (utilisateur.getRole() != Role.CLIENT) {
            return null;
        }
        return clientDao.findByUtilisateurId(utilisateur.getId()).map(Client::getId).orElse(null);
    }

    public Optional<Client> profilDuClient(Long clientId) {
        return clientDao.findById(clientId);
    }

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

    private static String telephoneOuNull(String telephone) {
        return telephone == null || telephone.isBlank() ? null : telephone.trim();
    }

    static String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
