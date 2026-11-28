# Scénario de la démonstration finale

Parcours de **10 minutes** qui couvre chaque exigence du sujet (section 14 du
[document de conception](conception/2026-10-23-design.md)). On suit une histoire unique :
un nouveau client, Paul Dupont, souscrit une assurance auto, se fait voler son autoradio et est
indemnisé. L'agent et l'administrateur interviennent à chaque étape.

Toutes les étapes sont disponibles dans la version 1.0.0.

## Préparation (avant l'arrivée du jury)

1. Repartir d'une base fraîche, pour que les données de démo soient datées du jour :

   ```bash
   docker compose down -v
   docker compose up --build
   ```

2. Mettre une clé Groq dans `.env` (`AI_API_KEY`) **avant** le `up`, sinon l'assistant affiche
   « L'assistant n'est pas configuré. ». Vérifier la connexion Internet : la page de statistiques
   charge Chart.js depuis jsDelivr.
3. Ouvrir trois fenêtres de navigation privée, une par rôle, sur <http://localhost:8080/>. Une
   session par fenêtre : on passe d'un rôle à l'autre sans se déconnecter.
4. Préparer un petit PDF sur le bureau, par exemple `plainte.pdf` (n'importe quel PDF de moins de 5 Mo).

| Fenêtre | Compte | Mot de passe |
|---|---|---|
| Client | `paul.dupont@exemple.fr` (créé pendant la démo) | `Demo1234!` |
| Agent | `agent1@assurflow.fr` | `Agent123!` |
| Admin | `admin@assurflow.fr` | `Admin123!` |
| Secours | `client1@assurflow.fr` (contrats actifs, sinistres à toutes les étapes) | `Client123!` |

## Déroulé

| Temps | Rôle | Action | Ce qu'on montre | Exigence |
|---|---|---|---|---|
| 0:00 | — | Présenter l'application en une phrase et les trois espaces. | Architecture MVC : servlets, JSP, Hibernate + JDBC. | Sujet |
| 0:30 | Visiteur | **Créer un compte** : Paul Dupont, `paul.dupont@exemple.fr`, `Demo1234!`, 12 rue des Lilas, 95000 Cergy, né le 15/03/1998. Tenter d'abord un mot de passe trop court pour montrer la validation. | Validation serveur des saisies, numéro client `CLI-000016` attribué. | Client : créer un compte |
| 1:15 | Client | Se connecter. **Mon profil** : changer le téléphone. | Modification des informations. | Client : modifier ses infos |
| 1:45 | Client | **Mes contrats → Demander un contrat → Assurance automobile → Choisir.** Cocher *Responsabilité civile* et *Vol*, début aujourd'hui, paiement mensuel, **Estimer** puis **Confirmer**. | Prime calculée (prix de base + garanties), contrat `CTR-2026-000031` en **En attente**. | Contrat, types, garanties |
| 2:30 | Agent | **Contrats** : filtrer sur *En attente*, ouvrir le contrat de Paul, **Valider la demande**. | Passage à **Actif**, 12 échéances créées. Montrer les autres actions : suspendre, résilier, renouveler. | Agent : créer/modifier des contrats ; statuts |
| 3:15 | Agent | Sur la fiche du contrat, **Enregistrer** la première échéance (mode *Carte*). | Paiement **Payé**, historique des paiements. | Agent : enregistrer les paiements |
| 3:45 | Client | **Mes paiements** : échéance payée, échéances à venir. | Paiements effectués, en attente, échéances. | Client : paiements |
| 4:00 | Client | **Mes sinistres → Déclarer un sinistre** : contrat auto, garantie *Vol*, type *Vol*, date du jour, 1 200 €, « Vol de l'autoradio sur le parking de la gare. ». Sur la fiche, **ajouter `plainte.pdf`**. | Sinistre `SIN-2026-000021` **Déclaré**, pièce téléchargeable. Un `.exe` renommé en `.pdf` est refusé (à montrer si le temps le permet). | Client : déclarer un sinistre, pièces justificatives |
| 5:00 | Agent | **Sinistres** → ouvrir `SIN-2026-000021` → **Prendre en charge**, ajouter un commentaire en cochant « Visible par le client », **Accepter le sinistre**, **Indemniser** 1 050 € (montant ≤ plafond − franchise : 20 000 − 150 €). | Statuts Déclaré → En analyse → Accepté → Indemnisé, historique avec auteurs. | Agent : sinistres, changer le statut, commenter, indemniser |
| 6:00 | Client | **Mes sinistres** puis **Mes demandes**. | Suivi du sinistre et de son historique ; demandes de souscription et sinistres réunis par date. | Client : suivre un sinistre, historique des demandes |
| 6:30 | Client | **Assistant** : cliquer sur les suggestions « Quels sont mes contrats actifs ? », « Où en est mon dernier sinistre ? », « Quels documents fournir pour un vol ? », « Quelle différence entre la garantie vol et la garantie incendie ? ». | Réponses tirées des données de Paul uniquement (outils limités au client connecté). | Client : assistant IA ; les 6 questions du sujet |
| 7:30 | Agent | **Clients** : rechercher « Dupont », ouvrir la fiche. **Statistiques** : changer la période. | Tous les clients sont consultables ; graphiques contrats, sinistres, clients. | Agent : clients, statistiques |
| 8:15 | Admin | **Utilisateurs → Nouveau compte** : Nadia Rahmani, `agent3@assurflow.fr`, rôle *Agent*. Montrer la désactivation d'un compte. | Gestion des utilisateurs et des rôles. | Admin : utilisateurs, rôles |
| 8:45 | Admin | **Types d'assurance → Nouveau type** : code `ANIMAUX`, *Assurance animaux*, 120 €, garanties *Responsabilité civile* et *Accident*. Revenir dans la fenêtre client : le type est proposé dans **Demander un contrat**. | Un nouveau type d'assurance sans écrire de code. | Admin : types d'assurance ; ajout facile d'un type |
| 9:15 | Admin | **Statistiques** : indicateurs financiers et de performance (chiffre d'affaires, sinistralité, délai de traitement, taux de refus). **Analyser** : synthèse IA. Sur les données de démo, la sinistralité dépasse 100 % : quelques grosses indemnisations face à des primes encore jeunes, la synthèse le relève comme point d'attention. | Statistiques globales ; l'IA ne reçoit que des chiffres agrégés. | Admin : statistiques globales, indicateurs ; IA pour les analyses |
| 9:45 | — | Conclure : version Spring Boot en cours (même base, mêmes entités), dépôt lançable en une commande. | | Refaire en Spring Boot |

## Si quelque chose se passe mal

| Problème | Solution immédiate |
|---|---|
| L'assistant répond « non configuré » ou met trop de temps | Montrer la page avec le compte `client1` (historique déjà rempli si on l'a préparé) et expliquer le repli sans clé. |
| Une étape de Paul échoue | Continuer avec `client1@assurflow.fr` : contrats actifs `CTR-2026-000001` (auto) et `CTR-2026-000002` (habitation), sinistres à toutes les étapes. |
| Sinistre à traiter côté agent | `SIN-2026-000004` (client1, *Déclaré*) et `SIN-2026-000002` (client1, *En analyse*) existent dès le démarrage. |
| Contrats en attente | `CTR-2026-000003` (client1), `CTR-2026-000012`, `CTR-2026-000020`, `CTR-2026-000025` sont *En attente* dès le démarrage. |
| Page de statistiques sans graphiques | Pas d'accès Internet (Chart.js) : les chiffres clés restent affichés en HTML. |

Les numéros `CTR-2026-000031` et `SIN-2026-000021` correspondent à une base fraîche. Ils sont
décalés si on a déjà créé des contrats ou des sinistres depuis le dernier `docker compose down -v`.
