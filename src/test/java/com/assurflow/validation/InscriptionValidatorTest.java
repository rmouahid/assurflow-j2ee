package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.service.dto.InscriptionDemande;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InscriptionValidatorTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 5);

    private final InscriptionValidator validator = new InscriptionValidator();

    /** Demande valide, que chaque test modifie sur un seul champ. */
    private static InscriptionDemande valide() {
        return new InscriptionDemande("jean.dupont@mail.fr", "secret123", "Dupont", "Jean", "06 12 34 56 78",
                "1 rue de la Paix", "95000", "Cergy", LocalDate.of(2000, 1, 15));
    }

    private Map<String, String> valider(InscriptionDemande d) {
        return validator.valider(d, d.motDePasse(), AUJOURDHUI);
    }

    private static InscriptionDemande avec(String champ, Object valeur) {
        InscriptionDemande d = valide();
        return new InscriptionDemande(
                champ.equals("email") ? (String) valeur : d.email(),
                champ.equals("motDePasse") ? (String) valeur : d.motDePasse(),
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

    @Test
    void emailObligatoire() {
        assertEquals(Map.of("email", "L'e-mail est obligatoire."), valider(avec("email", null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jean.dupont", "jean@mail", "jean @mail.fr", "@mail.fr"})
    void emailMalForme(String email) {
        assertEquals(Map.of("email", "L'e-mail n'est pas valide."), valider(avec("email", email)));
    }

    @Test
    void emailTropLong() {
        String email = "a".repeat(250) + "@mail.fr";
        assertEquals(Map.of("email", "L'e-mail n'est pas valide."), valider(avec("email", email)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc1234", "abcdefgh", "12345678"})
    void motDePasseTropFaible(String motDePasse) {
        assertEquals(Map.of("motDePasse",
                        "Le mot de passe doit contenir au moins 8 caractères, dont une lettre et un chiffre."),
                valider(avec("motDePasse", motDePasse)));
    }

    @Test
    void confirmationDifferente() {
        assertEquals(Map.of("confirmation", "Les mots de passe ne correspondent pas."),
                validator.valider(valide(), "autre1234", AUJOURDHUI));
    }

    @Test
    void nomEtPrenomObligatoires() {
        assertEquals(Map.of("nom", "Le nom est obligatoire."), valider(avec("nom", null)));
        assertEquals(Map.of("prenom", "Le prénom est obligatoire."), valider(avec("prenom", null)));
        assertEquals(Map.of("nom", "Le nom est obligatoire."), valider(avec("nom", "x".repeat(101))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "06-12-ab", "+33 6 12 34 56 78 90 12"})
    void telephoneInvalide(String telephone) {
        assertEquals(Map.of("telephone", "Le numéro de téléphone n'est pas valide."),
                valider(avec("telephone", telephone)));
    }

    @Test
    void adresseEtVilleObligatoires() {
        assertEquals(Map.of("adresse", "L'adresse est obligatoire."), valider(avec("adresse", null)));
        assertEquals(Map.of("ville", "La ville est obligatoire."), valider(avec("ville", null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"9500", "950000", "95O00"})
    void codePostalSurCinqChiffres(String codePostal) {
        assertEquals(Map.of("codePostal", "Le code postal doit contenir 5 chiffres."),
                valider(avec("codePostal", codePostal)));
    }

    @Test
    void dateDeNaissanceAbsenteOuFuture() {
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
    void plusieursErreursDansLOrdreDuFormulaire() {
        InscriptionDemande vide = new InscriptionDemande(null, null, null, null, null, null, null, null, null);
        assertEquals(java.util.List.of("email", "motDePasse", "nom", "prenom", "adresse", "codePostal", "ville",
                "dateNaissance"), java.util.List.copyOf(validator.valider(vide, null, AUJOURDHUI).keySet()));
    }
}
