package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.service.dto.ProfilDemande;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ProfilValidatorTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 5);

    private final ProfilValidator validator = new ProfilValidator();

    /** Demande valide, que chaque test modifie sur un seul champ. */
    private static ProfilDemande valide() {
        return new ProfilDemande("Dupont", "Jean", "06 12 34 56 78", "1 rue de la Paix", "95000", "Cergy",
                LocalDate.of(2000, 1, 15));
    }

    private Map<String, String> valider(ProfilDemande d) {
        return validator.valider(d, AUJOURDHUI);
    }

    private static ProfilDemande avec(String champ, Object valeur) {
        ProfilDemande d = valide();
        return new ProfilDemande(
                champ.equals("nom") ? (String) valeur : d.nom(),
                champ.equals("prenom") ? (String) valeur : d.prenom(),
                champ.equals("telephone") ? (String) valeur : d.telephone(),
                champ.equals("adresse") ? (String) valeur : d.adresse(),
                champ.equals("codePostal") ? (String) valeur : d.codePostal(),
                champ.equals("ville") ? (String) valeur : d.ville(),
                champ.equals("dateNaissance") ? (LocalDate) valeur : d.dateNaissance());
    }

    @Test
    void uneDemandeValideNeDonneAucuneErreur() {
        assertTrue(valider(valide()).isEmpty());
    }

    @Test
    void leTelephoneEstFacultatif() {
        assertTrue(valider(avec("telephone", null)).isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void nomObligatoire(String nom) {
        assertEquals(Map.of("nom", "Le nom est obligatoire."), valider(avec("nom", nom)));
    }

    @Test
    void nomEtPrenomTropLongs() {
        assertEquals(Map.of("nom", "Le nom est obligatoire."), valider(avec("nom", "a".repeat(101))));
        assertEquals(Map.of("prenom", "Le prénom est obligatoire."), valider(avec("prenom", "a".repeat(101))));
        assertTrue(valider(avec("nom", "a".repeat(100))).isEmpty());
    }

    @Test
    void prenomObligatoire() {
        assertEquals(Map.of("prenom", "Le prénom est obligatoire."), valider(avec("prenom", null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12", "06 12 34 56 78 90 12 34 56 78 90", "06/12/34"})
    void telephoneInvalide(String telephone) {
        assertEquals(Map.of("telephone", "Le numéro de téléphone n'est pas valide."),
                valider(avec("telephone", telephone)));
    }

    @Test
    void adresseObligatoireEtLimitee() {
        assertEquals(Map.of("adresse", "L'adresse est obligatoire."), valider(avec("adresse", null)));
        assertEquals(Map.of("adresse", "L'adresse est obligatoire."), valider(avec("adresse", "a".repeat(256))));
        assertTrue(valider(avec("adresse", "a".repeat(255))).isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"9500", "950000", "abcde", "95 00", "9500a"})
    void codePostalInvalide(String codePostal) {
        assertEquals(Map.of("codePostal", "Le code postal doit contenir 5 chiffres."),
                valider(avec("codePostal", codePostal)));
    }

    @Test
    void villeObligatoire() {
        assertEquals(Map.of("ville", "La ville est obligatoire."), valider(avec("ville", null)));
    }

    @Test
    void dateDeNaissanceAbsenteOuDansLeFutur() {
        assertEquals(Map.of("dateNaissance", "La date de naissance n'est pas valide."),
                valider(avec("dateNaissance", null)));
        assertEquals(Map.of("dateNaissance", "La date de naissance n'est pas valide."),
                valider(avec("dateNaissance", AUJOURDHUI.plusDays(1))));
    }

    @Test
    void ilFautAvoirDixHuitAns() {
        assertEquals(Map.of("dateNaissance", "Vous devez avoir au moins 18 ans."),
                valider(avec("dateNaissance", AUJOURDHUI.minusYears(18).plusDays(1))));
        assertTrue(valider(avec("dateNaissance", AUJOURDHUI.minusYears(18))).isEmpty());
    }

    @Test
    void lesErreursSontDansLOrdreDuFormulaire() {
        ProfilDemande tout = new ProfilDemande(null, null, "abc", null, "1", null, null);

        assertEquals(List.of("nom", "prenom", "telephone", "adresse", "codePostal", "ville", "dateNaissance"),
                List.copyOf(valider(tout).keySet()));
    }

    @Test
    void pasDeRegleSurLEmailNiSurLeMotDePasse() {
        // ProfilDemande n'a ni e-mail ni mot de passe : aucune erreur ne peut les concerner.
        Map<String, String> erreurs = valider(new ProfilDemande(null, null, null, null, null, null, null));

        assertTrue(erreurs.keySet().stream().noneMatch(c -> c.equals("email") || c.startsWith("motDePasse")));
    }

    @Test
    void memesReglesEtMemesMessagesQueLInscription() {
        InscriptionValidator inscription = new InscriptionValidator();
        List<ProfilDemande> cas = List.of(
                valide(),
                new ProfilDemande(null, "", "abc", null, "1", "  ", null),
                new ProfilDemande("a".repeat(101), "a".repeat(101), "12", "a".repeat(256), "9500a", "a".repeat(101),
                        AUJOURDHUI.plusDays(3)),
                new ProfilDemande("Dupont", "Jean", null, "1 rue X", "95000", "Cergy", AUJOURDHUI.minusYears(17)));

        for (ProfilDemande p : cas) {
            InscriptionDemande i = new InscriptionDemande("jean@mail.fr", "secret123", p.nom(), p.prenom(),
                    p.telephone(), p.adresse(), p.codePostal(), p.ville(), p.dateNaissance());
            Map<String, String> attendu = new LinkedHashMap<>(inscription.valider(i, "secret123", AUJOURDHUI));

            assertEquals(attendu, valider(p), p.toString());
        }
    }
}
