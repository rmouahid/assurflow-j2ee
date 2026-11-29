# Journal des modifications

Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/), versions selon le
[versionnage sémantique](https://semver.org/lang/fr/).

## [1.0.1] — 2026-11-29

### Corrections

- Administrateur : le formulaire de création et de modification d'un type d'assurance renvoyait une
  erreur 500 (apostrophe dans une expression EL de la JSP) (#137).

## [1.0.0] — 2026-11-28

Première version complète d'AssurFlow en J2EE (servlets, JSP, Hibernate et JDBC sur PostgreSQL),
gelée avant la reprise en Spring Boot.

### Socle

- Architecture MVC : couche web commune aux servlets, mise en page JSP, messages flash, pages d'erreur.
- Un `EntityManager` par requête, transactions explicites, DAO générique Hibernate, pagination des listes.
- Filtres d'encodage, de protection CSRF, d'authentification et de contrôle d'accès par rôle.
- Schéma versionné par Flyway (`V1` à `V8`), comptes et données de démonstration datés du premier lancement.
- Lancement en une commande avec Docker Compose (PostgreSQL 16 + Tomcat 10.1), intégration continue GitHub Actions.

### Comptes

- Visiteur : création d'un compte client.
- Connexion, déconnexion, changement de mot de passe ; le client modifie ses informations.
- Administrateur : liste et recherche des utilisateurs, création d'un compte agent ou administrateur,
  changement de rôle, activation et désactivation.
- Agent : liste, recherche et fiche des clients.
- Client : historique de ses demandes (souscriptions et sinistres).

### Contrats et garanties

- Calcul de la prime, demande de souscription par le client, création d'un contrat par l'agent.
- Recherche et fiche des contrats ; valider, refuser, modifier, suspendre, réactiver, résilier, renouveler.
- Expiration automatique des contrats échus.
- Agent : catalogue des garanties. Administrateur : types d'assurance et garanties proposées, sans code.

### Paiements

- Échéances générées à l'activation selon la fréquence (mensuelle, trimestrielle, annuelle).
- Enregistrement d'un paiement par l'agent ; page « Mes paiements » du client.

### Sinistres

- Déclaration par le client sur un contrat actif, avec contrôle de la garantie et de la date.
- Dépôt et téléchargement des pièces justificatives (PDF, JPG, PNG, 5 Mo, 5 pièces, type vérifié aux premiers octets).
- Agent : liste filtrée, fiche de traitement, prise en charge, acceptation, refus motivé, indemnisation
  plafonnée, commentaires visibles du client ou internes, historique des statuts.
- Client : suivi de ses sinistres et de leur historique.

### Statistiques

- Indicateurs clients, contrats et sinistres en JDBC ; tableau de bord de l'agent avec graphiques.
- Administrateur : statistiques globales, indicateurs financiers (chiffre d'affaires, primes, indemnisations,
  revenus par mois) et de performance (sinistralité, refus, renouvellement, retards, délai de traitement).

### Assistant IA

- Client LLM au format Chat Completions configurable (Groq par défaut), repli « non configuré » sans clé.
- Assistant du client : six outils limités au client connecté, consigne système, 20 questions par heure,
  contexte de 10 messages, historique conservé ; page de discussion.
- Synthèse IA des statistiques de l'administrateur, à partir des seuls indicateurs agrégés.

### Documentation

- Document de conception, diagramme de classes, README (lancement avec ou sans Docker, problèmes fréquents),
  scénario de la démonstration finale.

[1.0.1]: https://github.com/rmouahid/assurflow-j2ee/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/rmouahid/assurflow-j2ee/releases/tag/v1.0.0
