package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.model.Role;
import com.assurflow.service.dto.PersonnelDemande;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;

class PersonnelValidatorTest {

    private final PersonnelValidator validator = new PersonnelValidator();

    private static PersonnelDemande demande(Role role) {
        return new PersonnelDemande("lea.durand@assurflow.fr", "Durand", "Léa", null, role, "agent2026");
    }

    @Test
    void unAgentEtUnAdminSontAcceptes() {
        assertTrue(validator.valider(demande(Role.AGENT)).isEmpty());
        assertTrue(validator.valider(demande(Role.ADMIN)).isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = Role.class, names = "CLIENT")
    void leRoleClientOuAbsentEstRefuse(Role role) {
        assertEquals(Map.of("role", "Le rôle choisi n'est pas valide."), validator.valider(demande(role)));
    }

    @Test
    void emailObligatoire() {
        PersonnelDemande d = new PersonnelDemande(null, "Durand", "Léa", null, Role.AGENT, "agent2026");
        assertEquals(Map.of("email", "L'e-mail est obligatoire."), validator.valider(d));
    }

    @Test
    void memesMessagesQuALInscription() {
        PersonnelDemande d = new PersonnelDemande("pas-un-email", " ", "", "abc", Role.AGENT, "court");
        Map<String, String> erreurs = validator.valider(d);

        assertEquals(InscriptionValidator.EMAIL_INVALIDE, erreurs.get("email"));
        assertEquals(InscriptionValidator.MOT_DE_PASSE, erreurs.get("motDePasse"));
        assertEquals(InscriptionValidator.PRENOM, erreurs.get("prenom"));
        assertEquals(InscriptionValidator.NOM, erreurs.get("nom"));
        assertEquals(InscriptionValidator.TELEPHONE, erreurs.get("telephone"));
    }

    @Test
    void lesErreursSuiventLOrdreDuFormulaire() {
        PersonnelDemande d = new PersonnelDemande(null, null, null, "abc", null, null);
        assertEquals(List.of("email", "motDePasse", "prenom", "nom", "telephone", "role"),
                List.copyOf(validator.valider(d).keySet()));
    }
}
