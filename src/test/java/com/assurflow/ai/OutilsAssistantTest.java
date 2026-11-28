package com.assurflow.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.GarantieDao;
import com.assurflow.dao.PieceRequiseDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.PieceRequise;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeAssurance;
import com.assurflow.model.TypeSinistre;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OutilsAssistantTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long CLIENT = 5L;
    private final ContratDao contratDao = mock(ContratDao.class);
    private final SinistreDao sinistreDao = mock(SinistreDao.class);
    private final GarantieDao garantieDao = mock(GarantieDao.class);
    private final PieceRequiseDao pieceRequiseDao = mock(PieceRequiseDao.class);
    private final TypeAssuranceDao typeAssuranceDao = mock(TypeAssuranceDao.class);
    private final OutilsAssistant outils = new OutilsAssistant(CLIENT, contratDao, sinistreDao, garantieDao, pieceRequiseDao,
            typeAssuranceDao);

    @Test
    void lesSixSchemasNExposentAucunIdentifiantClient() throws JsonProcessingException {
        Map<String, Integer> nombreArguments = Map.of(
                "mes_contrats", 1, "garanties_du_contrat", 1, "catalogue_garanties", 0,
                "mes_sinistres", 0, "statut_sinistre", 1, "pieces_requises", 1);
        assertEquals(nombreArguments.keySet(), Set.copyOf(outils.definitions().stream().map(OutilDefinition::nom).toList()));
        assertEquals(6, outils.definitions().size());
        for (OutilDefinition definition : outils.definitions()) {
            JsonNode schema = JSON.readTree(definition.schemaJson());
            assertEquals("object", schema.path("type").asText());
            assertTrue(schema.path("additionalProperties").isBoolean());
            assertFalse(schema.path("additionalProperties").asBoolean());
            assertFalse(schema.path("properties").has("clientId"));
            assertEquals(nombreArguments.get(definition.nom()), schema.path("properties").size());
        }
        JsonNode contrats = schema("mes_contrats");
        assertEquals(StatutContrat.values().length, contrats.path("properties").path("statut").path("enum").size());
        assertTrue(contrats.path("required").isEmpty());
        assertEquals("numero", schema("garanties_du_contrat").path("required").get(0).asText());
        assertEquals("typeSinistre", schema("pieces_requises").path("required").get(0).asText());
    }

    @Test
    void mesContratsFiltreSurLeStatutFacultatif() throws JsonProcessingException {
        when(contratDao.findByClientAvecType(CLIENT)).thenReturn(List.of(
                contrat("CTR-2026-000001", StatutContrat.ACTIF),
                contrat("CTR-2026-000002", StatutContrat.EXPIRE)));

        JsonNode actifs = executer("mes_contrats", """
                {"statut":"ACTIF"}
                """);

        assertEquals(1, actifs.size());
        assertEquals("CTR-2026-000001", actifs.get(0).path("numero").asText());
        assertEquals("Assurance automobile", actifs.get(0).path("typeAssurance").asText());
        assertEquals("ACTIF", actifs.get(0).path("statut").asText());
        assertEquals("2026-01-01", actifs.get(0).path("dateDebut").asText());
        assertEquals("2026-12-31", actifs.get(0).path("dateFin").asText());
        assertEquals(2, executer("mes_contrats", "{}").size());
    }

    @Test
    void garantiesDuContratConsulteSeulementLesContratsDuClient() throws JsonProcessingException {
        Contrat contrat = contrat("CTR-2026-000001", StatutContrat.ACTIF);
        contrat.setGaranties(Set.of(garantie()));
        when(contratDao.findByClient(CLIENT)).thenReturn(List.of(contrat));

        JsonNode resultat = executer("garanties_du_contrat", """
                {"numero":"CTR-2026-000001"}
                """);

        assertEquals("CTR-2026-000001", resultat.path("numero").asText());
        assertEquals("Vol", resultat.path("garanties").get(0).path("nom").asText());
        assertEquals("introuvable", executer("garanties_du_contrat", """
                {"numero":"CTR-2026-000099"}
                """).path("erreur").asText());
        verify(contratDao, times(2)).findByClient(CLIENT);
        verifyNoMoreInteractions(contratDao);
    }

    @Test
    void catalogueGarantiesExposeLesConditionsDesGarantiesActives() throws JsonProcessingException {
        when(garantieDao.findActives()).thenReturn(List.of(garantie()));
        when(typeAssuranceDao.findAllAvecGaranties()).thenReturn(List.of(
                type("Assurance auto", true, garantie()),
                type("Assurance habitation", true),
                type("Ancienne formule auto", false, garantie())));

        JsonNode resultat = executer("catalogue_garanties", "{}").get(0);

        assertEquals("VOL", resultat.path("code").asText());
        assertEquals("Vol du véhicule et de ses accessoires \"fixes\".", resultat.path("description").asText());
        assertEquals(5000, resultat.path("plafond").asInt());
        assertEquals(200, resultat.path("franchise").asInt());
        assertEquals(75, resultat.path("tarifAnnuel").asInt());
        assertEquals("[\"Assurance auto\"]", resultat.path("typesAssurance").toString());
        verify(garantieDao).findActives();
        verifyNoInteractions(contratDao, sinistreDao, pieceRequiseDao);
    }

    @Test
    void mesSinistresListeLesDeclarationsDuClientDansLOrdreDuDao() throws JsonProcessingException {
        preparerSinistres();

        JsonNode resultat = executer("mes_sinistres", "{}");

        assertEquals(2, resultat.size());
        assertEquals("SIN-2026-000002", resultat.get(0).path("numero").asText());
        assertEquals("SIN-2026-000001", resultat.get(1).path("numero").asText());
        assertEquals("CTR-2026-000001", resultat.get(0).path("contrat").asText());
        assertEquals("VOL", resultat.get(0).path("typeSinistre").asText());
        assertEquals("EN_ANALYSE", resultat.get(0).path("statut").asText());
    }

    @Test
    void statutSinistreDonneLeDernierOuLeNumeroDuClientDemande() throws JsonProcessingException {
        preparerSinistres();

        assertEquals("SIN-2026-000002", executer("statut_sinistre", "{}").path("numero").asText());
        JsonNode ancien = executer("statut_sinistre", """
                {"numero":"SIN-2026-000001"}
                """);
        assertEquals("DECLARE", ancien.path("statut").asText());
        assertEquals("2026-01-02T10:00", ancien.path("dateDeclaration").asText());
        assertEquals("introuvable", executer("statut_sinistre", """
                {"numero":"SIN-2026-000099"}
                """).path("erreur").asText());
        verify(sinistreDao, times(3)).findByClientAvecContrat(CLIENT);
        verifyNoMoreInteractions(sinistreDao);
    }

    @Test
    void piecesRequisesRetourneLeReferentielDuType() throws JsonProcessingException {
        PieceRequise piece = new PieceRequise();
        piece.setLibelle("Récépissé du dépôt de plainte");
        when(pieceRequiseDao.findByType(TypeSinistre.VOL)).thenReturn(List.of(piece));

        JsonNode resultat = executer("pieces_requises", """
                {"typeSinistre":"VOL"}
                """);

        assertEquals(1, resultat.size());
        assertEquals("Récépissé du dépôt de plainte", resultat.get(0).asText());
        verify(pieceRequiseDao).findByType(TypeSinistre.VOL);
        verifyNoInteractions(contratDao, garantieDao, sinistreDao);
    }

    @ParameterizedTest
    @MethodSource("appelsInvalides")
    void lesAppelsInvalidesRetournentUneErreurSansConsulterLaBase(String nom, String arguments)
            throws JsonProcessingException {
        JsonNode resultat = executer(nom, arguments);

        assertTrue(resultat.path("erreur").isTextual());
        verifyNoInteractions(contratDao, garantieDao, sinistreDao, pieceRequiseDao);
    }

    private static Stream<Arguments> appelsInvalides() {
        return Stream.of(
                Arguments.of("outil_imaginaire", "{}"),
                Arguments.of(null, "{}"),
                Arguments.of("mes_contrats", null),
                Arguments.of("mes_contrats", "{"),
                Arguments.of("mes_contrats", "[]"),
                Arguments.of("mes_contrats", "{} {}"),
                Arguments.of("mes_contrats", "{\"statut\":\"ACTIF\",\"statut\":\"EXPIRE\"}"),
                Arguments.of("mes_contrats", "{\"statut\":\"INVALIDE\"}"),
                Arguments.of("mes_contrats", "{\"statut\":\"ACTIF\",\"clientId\":99}"),
                Arguments.of("mes_sinistres", "{\"clientId\":99}"),
                Arguments.of("garanties_du_contrat", "{}"),
                Arguments.of("garanties_du_contrat", "{\"numero\":true}"),
                Arguments.of("statut_sinistre", "{\"numero\":null}"),
                Arguments.of("statut_sinistre", "{\"numero\":\" \"}"),
                Arguments.of("pieces_requises", "{\"typeSinistre\":\"INVALIDE\"}"),
                Arguments.of("catalogue_garanties", "{\"filtre\":\"VOL\"}")
        );
    }

    private JsonNode executer(String nom, String arguments) throws JsonProcessingException {
        return JSON.readTree(outils.executer(new AppelOutil("appel-1", nom, arguments)));
    }

    private JsonNode schema(String nom) throws JsonProcessingException {
        return JSON.readTree(outils.definitions().stream().filter(o -> nom.equals(o.nom())).findFirst().orElseThrow().schemaJson());
    }

    private void preparerSinistres() {
        when(sinistreDao.findByClientAvecContrat(CLIENT)).thenReturn(List.of(
                sinistre("SIN-2026-000002", StatutSinistre.EN_ANALYSE, LocalDateTime.of(2026, 1, 3, 10, 0)),
                sinistre("SIN-2026-000001", StatutSinistre.DECLARE, LocalDateTime.of(2026, 1, 2, 10, 0))));
    }

    private static Contrat contrat(String numero, StatutContrat statut) {
        TypeAssurance type = new TypeAssurance();
        type.setNom("Assurance automobile");
        Contrat contrat = new Contrat();
        contrat.setNumero(numero);
        contrat.setTypeAssurance(type);
        contrat.setStatut(statut);
        contrat.setDateDebut(LocalDate.of(2026, 1, 1));
        contrat.setDateFin(LocalDate.of(2026, 12, 31));
        return contrat;
    }

    private static Sinistre sinistre(String numero, StatutSinistre statut, LocalDateTime date) {
        Sinistre sinistre = new Sinistre();
        sinistre.setNumero(numero);
        sinistre.setContrat(contrat("CTR-2026-000001", StatutContrat.ACTIF));
        sinistre.setTypeSinistre(TypeSinistre.VOL);
        sinistre.setStatut(statut);
        sinistre.setDateDeclaration(date);
        sinistre.setDateSurvenance(date.toLocalDate().minusDays(1));
        return sinistre;
    }

    private static TypeAssurance type(String nom, boolean actif, Garantie... garanties) {
        TypeAssurance type = new TypeAssurance();
        type.setNom(nom);
        type.setActif(actif);
        type.setGarantiesDisponibles(new HashSet<>(Set.of(garanties)));
        return type;
    }

    private static Garantie garantie() {
        Garantie garantie = new Garantie();
        garantie.setCode("VOL");
        garantie.setNom("Vol");
        garantie.setDescription("Vol du véhicule et de ses accessoires \"fixes\".");
        garantie.setPlafond(new BigDecimal("5000.00"));
        garantie.setFranchise(new BigDecimal("200.00"));
        garantie.setTarifAnnuel(new BigDecimal("75.00"));
        return garantie;
    }
}
