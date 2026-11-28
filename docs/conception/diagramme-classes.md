# Diagramme de classes

Livrable « partie conception ». Le diagramme représente les classes du modèle métier
(`com.assurflow.model`), leurs attributs avec leur type Java et toutes les associations,
avec leurs multiplicités des deux côtés. Il suit la section 6 du
[document de conception](2026-10-23-design.md) et reprend les noms du code. L'identifiant `id`
est hérité de `BaseEntity`, la classe mère technique de toutes les entités : elle n'est pas
dessinée pour garder le schéma lisible.

Version image pour le rapport : [diagramme-classes.png](diagramme-classes.png).

```mermaid
classDiagram
    class Utilisateur {
        Long id
        String email
        String motDePasseHash
        String nom
        String prenom
        String telephone
        Role role
        boolean actif
        LocalDateTime dateCreation
    }

    class Client {
        Long id
        String numeroClient
        String adresse
        String codePostal
        String ville
        LocalDate dateNaissance
    }

    class TypeAssurance {
        Long id
        String code
        String nom
        String description
        BigDecimal prixBase
        boolean actif
    }

    class Garantie {
        Long id
        String code
        String nom
        String description
        BigDecimal plafond
        BigDecimal franchise
        BigDecimal tarifAnnuel
        boolean actif
    }

    class Contrat {
        Long id
        String numero
        LocalDate dateDebut
        LocalDate dateFin
        BigDecimal prime
        FrequencePaiement frequencePaiement
        StatutContrat statut
        String motifStatut
        LocalDateTime dateCreation
    }

    class Paiement {
        Long id
        String reference
        BigDecimal montant
        LocalDate dateEcheance
        LocalDate datePaiement
        ModePaiement modePaiement
        StatutPaiement statut
    }

    class Sinistre {
        Long id
        String numero
        TypeSinistre typeSinistre
        LocalDate dateSurvenance
        LocalDateTime dateDeclaration
        String description
        BigDecimal montantEstime
        StatutSinistre statut
        BigDecimal montantIndemnisation
        String motifRefus
        LocalDateTime dateDecision
    }

    class PieceJustificative {
        Long id
        String nomOriginal
        String cheminStockage
        String typeMime
        long taille
        LocalDateTime dateDepot
    }

    class CommentaireSinistre {
        Long id
        String contenu
        boolean visibleClient
        LocalDateTime dateCreation
    }

    class HistoriqueStatutSinistre {
        Long id
        StatutSinistre ancienStatut
        StatutSinistre nouveauStatut
        LocalDateTime dateChangement
        String commentaire
    }

    class PieceRequise {
        Long id
        TypeSinistre typeSinistre
        String libelle
    }

    class MessageIA {
        Long id
        RoleMessage role
        String contenu
        LocalDateTime dateCreation
    }

    class Role {
        <<enumeration>>
        CLIENT
        AGENT
        ADMIN
    }

    class StatutContrat {
        <<enumeration>>
        EN_ATTENTE
        ACTIF
        SUSPENDU
        EXPIRE
        RESILIE
    }

    class FrequencePaiement {
        <<enumeration>>
        MENSUELLE
        TRIMESTRIELLE
        ANNUELLE
    }

    class ModePaiement {
        <<enumeration>>
        CARTE
        VIREMENT
        PRELEVEMENT
        CHEQUE
        ESPECES
    }

    class StatutPaiement {
        <<enumeration>>
        EN_ATTENTE
        PAYE
        ANNULE
    }

    class TypeSinistre {
        <<enumeration>>
        ACCIDENT
        VOL
        INCENDIE
        DEGAT_DES_EAUX
        BRIS_DE_GLACE
        CATASTROPHE_NATURELLE
        MALADIE
        ANNULATION_VOYAGE
        AUTRE
    }

    class StatutSinistre {
        <<enumeration>>
        DECLARE
        EN_ANALYSE
        ACCEPTE
        REFUSE
        INDEMNISE
    }

    class RoleMessage {
        <<enumeration>>
        UTILISATEUR
        ASSISTANT
    }


    Utilisateur "1" -- "0..1" Client : compte du client
    Client "1" -- "0..*" Contrat : souscrit
    TypeAssurance "1" -- "0..*" Contrat : type du contrat
    TypeAssurance "0..*" -- "0..*" Garantie : garanties disponibles
    Contrat "0..*" -- "0..*" Garantie : garanties souscrites
    Utilisateur "0..1" -- "0..*" Contrat : agent qui suit
    Contrat "0..1" -- "0..1" Contrat : renouvelle
    Contrat "1" -- "0..*" Paiement : échéances
    Contrat "1" -- "0..*" Sinistre : sinistres déclarés
    Garantie "1" -- "0..*" Sinistre : garantie concernée
    Utilisateur "0..1" -- "0..*" Sinistre : agent traitant
    Sinistre "1" -- "0..*" PieceJustificative : pièces
    Sinistre "1" -- "0..*" CommentaireSinistre : commentaires
    Utilisateur "1" -- "0..*" CommentaireSinistre : auteur
    Sinistre "1" -- "0..*" HistoriqueStatutSinistre : historique
    Utilisateur "1" -- "0..*" HistoriqueStatutSinistre : auteur
    Client "1" -- "0..*" MessageIA : conversation

    Utilisateur ..> Role
    Contrat ..> StatutContrat
    Contrat ..> FrequencePaiement
    Paiement ..> ModePaiement
    Paiement ..> StatutPaiement
    Sinistre ..> TypeSinistre
    Sinistre ..> StatutSinistre
    HistoriqueStatutSinistre ..> StatutSinistre
    PieceRequise ..> TypeSinistre
    MessageIA ..> RoleMessage
```

## Lecture des associations

| Association | Multiplicités | Signification |
|---|---|---|
| Utilisateur — Client | 1 — 0..1 | Tout client a un compte ; un agent ou un administrateur n'a pas de fiche client. |
| Client — Contrat | 1 — 0..* | Un contrat appartient à un seul client. |
| TypeAssurance — Contrat | 1 — 0..* | Chaque contrat est d'un type (auto, habitation…). |
| TypeAssurance — Garantie | 0..* — 0..* | Garanties qu'un type propose à la souscription (`type_assurance_garantie`). |
| Contrat — Garantie | 0..* — 0..* | Garanties choisies à la souscription (`contrat_garantie`). Elles ne changent pas si le type évolue. |
| Utilisateur — Contrat | 0..1 — 0..* | Agent qui suit le contrat ; vide tant qu'aucun agent ne l'a pris en charge. |
| Contrat — Contrat | 0..1 — 0..1 | Un renouvellement pointe vers son contrat d'origine ; un contrat n'est renouvelé qu'une fois (`contrat_origine_id` unique). |
| Contrat — Paiement | 1 — 0..* | Échéances du contrat, payées ou non. |
| Contrat — Sinistre | 1 — 0..* | Un sinistre est déclaré sur un contrat. |
| Garantie — Sinistre | 1 — 0..* | Garantie mise en jeu, choisie parmi celles du contrat. |
| Utilisateur — Sinistre | 0..1 — 0..* | Agent traitant, renseigné à la prise en charge. |
| Sinistre — PieceJustificative | 1 — 0..* | Pièces déposées par le client (5 au plus). |
| Sinistre — CommentaireSinistre | 1 — 0..* | Échanges sur le dossier ; l'auteur est un utilisateur. |
| Sinistre — HistoriqueStatutSinistre | 1 — 0..* | Chaque changement de statut, avec son auteur. |
| Client — MessageIA | 1 — 0..* | Historique de la conversation avec l'assistant. |

Les flèches en pointillés indiquent l'enum utilisé par un attribut. `PieceRequise` n'est
pas associée à une entité : c'est le référentiel des documents à fournir, indexé par
`TypeSinistre`.

## Écarts avec la section 6 du document de conception

La section 6 a servi de point de départ. Les noms suivants viennent du code, qui fait foi :

- `CommentaireSinistre.date` et `MessageIA.date` s'appellent `dateCreation`, et
  `HistoriqueStatutSinistre.date` s'appelle `dateChangement` ;
- `Sinistre.dateDecision` a été ajouté (date d'acceptation ou de refus, utilisée par les statistiques) ;
- les associations vers `Utilisateur` (agent du contrat, agent traitant, auteurs) sont
  représentées ici, alors qu'elles ne figuraient pas sur le schéma de la section 6 ;
- le renouvellement est en 0..1 — 0..1 et non en 0..1 — *, à cause de la contrainte d'unicité de `contrat_origine_id`.
