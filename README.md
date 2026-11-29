# AssurFlow — version J2EE

[![CI](https://github.com/rmouahid/assurflow-j2ee/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/rmouahid/assurflow-j2ee/actions/workflows/ci.yml)

AssurFlow est une plateforme web de gestion d'assurance. Les clients y souscrivent des contrats,
déclarent et suivent leurs sinistres. Les agents traitent les demandes, les paiements et les
indemnisations, et l'administrateur pilote l'activité avec des statistiques et une synthèse IA.

![Traitement d'un sinistre par un agent](docs/captures/07-agent-traitement-sinistre.png)

Projet J2EE (ING2 GSI, 2026-2027), lançable en une commande :

```bash
git clone https://github.com/rmouahid/assurflow-j2ee.git && cd assurflow-j2ee
cp .env.example .env && docker compose up --build
```

Puis ouvrir <http://localhost:8080/> et se connecter avec un des [comptes de démo](#comptes-de-démo).
La version Spring Boot vit dans le dépôt
[assurflow-spring](https://github.com/rmouahid/assurflow-spring).

## Fonctionnalités

| Rôle | Ce qu'il peut faire |
|---|---|
| **Visiteur** | Créer un compte client (numéro `CLI-…` attribué, saisies validées côté serveur). |
| **Client** | Modifier son profil et son mot de passe ; demander un contrat en choisissant ses garanties, avec estimation de la prime ; consulter ses contrats, ses paiements et ses échéances ; déclarer un sinistre, déposer les pièces justificatives (PDF, JPG, PNG) et suivre son traitement ; retrouver toutes ses demandes ; interroger l'assistant IA sur ses propres données. |
| **Agent** | Rechercher les clients et consulter leur fiche ; créer, valider, suspendre, résilier et renouveler les contrats ; enregistrer les paiements ; traiter les sinistres (prise en charge, acceptation, refus motivé, indemnisation plafonnée, commentaires internes ou visibles du client) ; gérer les garanties ; tableau de bord statistique. |
| **Administrateur** | Gérer les comptes et les rôles (création, désactivation) ; créer des types d'assurance et leurs garanties sans écrire de code ; statistiques globales, indicateurs financiers et de performance ; synthèse IA de l'activité. |

## Captures d'écran

Prises sur une base fraîche, avec les seules données de démonstration.

| | |
|---|---|
| ![Accueil](docs/captures/01-accueil.png) **Accueil** | ![Demande de contrat](docs/captures/03-souscription.png) **Client** : demande de contrat et estimation de la prime |
| ![Déclaration de sinistre](docs/captures/06-declaration-sinistre.png) **Client** : déclaration d'un sinistre | ![Suivi du sinistre](docs/captures/02-client-suivi-sinistre.png) **Client** : suivi du sinistre et de son historique |
| ![Assistant](docs/captures/08-assistant.png) **Client** : assistant IA (ici sans clé API) | ![Liste des sinistres](docs/captures/04-agent-sinistres.png) **Agent** : sinistres à traiter |
| ![Fiche contrat](docs/captures/05-agent-fiche-contrat.png) **Agent** : fiche d'un contrat et ses échéances | ![Statistiques agent](docs/captures/09-agent-statistiques.png) **Agent** : tableau de bord |
| ![Utilisateurs](docs/captures/10-admin-utilisateurs.png) **Admin** : comptes et rôles | ![Statistiques globales](docs/captures/11-admin-statistiques.png) **Admin** : statistiques globales et synthèse IA |

## Architecture

Application MVC en couches, packagée en WAR pour Tomcat :

```text
navigateur ─► filtres (UTF-8, CSRF, EntityManager par requête, authentification et rôles)
           ─► controller  servlets : lisent la requête, valident, appellent un service, choisissent la vue
           ─► validation  un validateur par formulaire (champ → message d'erreur)
           ─► service     règles métier, transitions de statut, transactions
           ─► dao         Hibernate 6 (DAO générique + un DAO par entité) ; StatistiqueDao en JDBC
           ─► PostgreSQL 16, schéma versionné par Flyway
vues : JSP sous WEB-INF/views/{common,client,agent,admin}, Bootstrap 5, Chart.js
ai   : client « Chat Completions » (Groq par défaut), outils limités au client connecté
```

- **Hibernate** porte le modèle (entités JPA, relations, transactions) ; **JDBC** sert aux
  statistiques, écrites en SQL d'agrégation.
- Sécurité : mots de passe hachés (BCrypt), jeton CSRF sur tous les formulaires, contrôle de rôle
  par URL, pièces vérifiées sur leurs premiers octets, clé d'IA jamais journalisée.

Stack : Java 21, Servlets/JSP, Hibernate 6, JDBC, PostgreSQL 16, Flyway,
Apache Tomcat 10.1, Bootstrap 5, Chart.js.

## Lancer l'application

Deux possibilités :

- **Avec Docker** : une seule commande, rien d'autre à installer. C'est le plus simple.
- **Sans Docker** : avec Tomcat et PostgreSQL installés sur la machine.

Dans les deux cas, les [comptes de démo](#comptes-de-démo) sont créés au premier démarrage.
L'adresse change : <http://localhost:8080/> avec Docker, <http://localhost:8080/assurflow/> sans Docker.

## Lancer avec Docker

Seul Docker est nécessaire (Docker Desktop, ou Docker Engine avec le plugin Compose v2) :
ni Java, ni Maven, ni Tomcat, ni PostgreSQL à installer. Le port 8080 doit être libre.

```bash
git clone https://github.com/rmouahid/assurflow-j2ee.git
cd assurflow-j2ee
cp .env.example .env
docker compose up --build
```

Sous Windows (invite de commandes), remplacer `cp .env.example .env` par `copy .env.example .env`.

Le premier lancement télécharge les images et compile l'application : comptez quelques minutes.
Quand les logs indiquent que Tomcat a démarré (`Server startup in …`), ouvrir
<http://localhost:8080/>.

Les comptes pour se connecter sont dans la section [Comptes de démo](#comptes-de-démo).

### Arrêter, relancer, remettre à zéro

| Commande | Effet |
|---|---|
| `docker compose down` | Arrête et supprime les conteneurs ; la base et les fichiers déposés sont conservés. |
| `docker compose up` | Relance l'application avec les données conservées. |
| `docker compose up --build` | Reconstruit l'application après une modification du code. |
| `docker compose down -v` | Supprime aussi la base et les fichiers déposés : au prochain `up`, tout repart de zéro, avec les comptes de démo. |

## Lancer sans Docker

### Prérequis

| Outil | Version | Téléchargement |
|---|---|---|
| JDK | 21 | <https://adoptium.net/temurin/releases/?version=21> |
| Maven | 3.9 | <https://maven.apache.org/download.cgi> |
| PostgreSQL | 16 | <https://www.postgresql.org/download/> |
| Apache Tomcat | 10.1 (archive « Core », zip ou tar.gz) | <https://tomcat.apache.org/download-10.cgi> |

Pour vérifier les versions installées :

```bash
java -version
mvn -version
psql --version
```

Tomcat 9 ne convient pas (voir [Problèmes fréquents](#problèmes-fréquents)).

### Base de données

Ouvrir `psql` avec le compte administrateur de PostgreSQL :

| Système | Commande |
|---|---|
| Linux | `sudo -u postgres psql` |
| macOS (Homebrew) | `psql postgres` |
| Windows | « SQL Shell (psql) » du menu Démarrer, ou `psql -U postgres` |

Puis créer l'utilisateur et la base, dont il est propriétaire :

```sql
CREATE USER assurflow WITH PASSWORD 'assurflow';
CREATE DATABASE assurflow OWNER assurflow;
```

Quitter avec `\q`. Il n'y a rien d'autre à créer : les tables et les comptes de démo sont
ajoutés automatiquement au premier démarrage de l'application.

PostgreSQL doit écouter sur `localhost`, port `5432` (réglage par défaut).

### Configuration

L'application lit sa configuration dans des variables d'environnement :

| Variable | Rôle | Valeur par défaut |
|---|---|---|
| `DB_URL` | Adresse de la base | `jdbc:postgresql://localhost:5432/assurflow` |
| `DB_USER` | Utilisateur de la base | `assurflow` |
| `DB_PASSWORD` | Mot de passe de la base | `assurflow` |
| `UPLOAD_DIR` | Dossier des pièces justificatives (chemin absolu conseillé) | `./uploads` |
| `AI_API_KEY` | Clé du fournisseur d'IA ; sans clé, l'assistant affiche « non configuré » | vide |
| `AI_MODEL` | Modèle d'IA utilisé | `llama-3.3-70b-versatile` |
| `AI_BASE_URL` | Adresse de l'API du fournisseur d'IA (voir [Assistant IA](#assistant-ia)) | `https://api.groq.com/openai/v1` |

**Avec la base créée comme ci-dessus, il n'y a rien à configurer** : les valeurs par défaut suffisent.

Le fichier `.env.example` liste ces variables. Tomcat ne lit pas de fichier `.env` : celui-ci ne sert
qu'à Docker Compose. Pour changer une valeur sans Docker, la fournir à Tomcat de l'une de ces façons,
puis le redémarrer.

**Linux et macOS** : créer le fichier `bin/setenv.sh` dans le dossier de Tomcat (il n'existe pas
par défaut ; il n'a pas besoin d'être exécutable) :

```bash
export DB_URL="jdbc:postgresql://localhost:5432/assurflow"
export DB_USER="assurflow"
export DB_PASSWORD="assurflow"
export UPLOAD_DIR="/chemin/absolu/vers/uploads"
```

**Windows** : créer le fichier `bin\setenv.bat` dans le dossier de Tomcat :

```bat
set "DB_URL=jdbc:postgresql://localhost:5432/assurflow"
set "DB_USER=assurflow"
set "DB_PASSWORD=assurflow"
set "UPLOAD_DIR=C:\assurflow\uploads"
```

`setenv.bat` n'est pas lu si Tomcat est installé comme service Windows. Dans ce cas, ouvrir la
configuration du service (`tomcat10w.exe`, onglet « Java ») et ajouter une ligne par variable dans
« Java Options » : `-DDB_URL=jdbc:postgresql://localhost:5432/assurflow`, `-DDB_USER=assurflow`, etc.
(l'application accepte aussi ses réglages sous forme de propriétés Java).

**IntelliJ IDEA Ultimate** (l'édition Community n'intègre pas Tomcat : avec elle, suivre les étapes
ci-dessous, « Lancer ») :

1. `Run` > `Edit Configurations…` > `+` > `Tomcat Server` > `Local`.
2. Onglet `Server` : choisir le dossier d'installation de Tomcat 10.1 et, dans
   `Environment variables`, ajouter les variables à modifier.
3. Onglet `Deployment` : `+` > `Artifact…` > l'artefact `war exploded` du projet, avec
   `Application context` réglé sur `/assurflow`.
4. Lancer la configuration, puis ouvrir <http://localhost:8080/assurflow/>.

### Lancer

À la racine du projet, construire l'application (compilation et tests ; la première fois, Maven
télécharge les dépendances) :

```bash
mvn -B package
```

Copier le fichier produit dans le dossier `webapps` de Tomcat, puis démarrer Tomcat :

```bash
# Linux et macOS
cp target/assurflow.war /chemin/vers/tomcat/webapps/
/chemin/vers/tomcat/bin/startup.sh
```

```bat
rem Windows
copy target\assurflow.war C:\chemin\vers\tomcat\webapps\
C:\chemin\vers\tomcat\bin\startup.bat
```

Ouvrir <http://localhost:8080/assurflow/>. Le nom du fichier fixe l'adresse : `assurflow.war` donne
`/assurflow/`. Au premier démarrage, les logs de Tomcat (`logs/catalina.out`) indiquent
`Migrations appliquées : 8`.

Pour arrêter Tomcat : `bin/shutdown.sh` (ou `bin\shutdown.bat`). Après une modification du code,
reconstruire avec `mvn -B package` et recopier le fichier `assurflow.war` : Tomcat redéploie
l'application tout seul.

## Assistant IA

L'assistant appelle une API « Chat Completions » au format OpenAI. Le fournisseur retenu est
**Groq**, dont l'offre gratuite suffit pour le projet : créer une clé sur
<https://console.groq.com/keys> et la mettre dans `AI_API_KEY` (fichier `.env` avec Docker).

Sans clé, l'application démarre et tout fonctionne ; seul l'assistant affiche « L'assistant n'est
pas configuré. ». La clé n'est jamais écrite dans les journaux.

Le même format est proposé par d'autres fournisseurs : il suffit de changer `AI_BASE_URL` et
`AI_MODEL`, sans toucher au code.

| Fournisseur | `AI_BASE_URL` | Exemple de `AI_MODEL` |
|---|---|---|
| Groq (par défaut) | `https://api.groq.com/openai/v1` | `llama-3.3-70b-versatile` |
| Mistral | `https://api.mistral.ai/v1` | `mistral-small-latest` |
| Google Gemini | `https://generativelanguage.googleapis.com/v1beta/openai` | un modèle Gemini de la documentation du fournisseur |
| Ollama (local, sans clé réelle : mettre n'importe quelle valeur) | `http://localhost:11434/v1` | `llama3.1` |

## Comptes de démo

Ils sont créés automatiquement au premier démarrage, sur une base vide (avec ou sans Docker).

| E-mail | Mot de passe | Rôle | Prénom Nom |
|---|---|---|---|
| `admin@assurflow.fr` | `Admin123!` | Administrateur | Alice Martin |
| `agent1@assurflow.fr` | `Agent123!` | Agent | Bruno Leroy |
| `agent2@assurflow.fr` | `Agent123!` | Agent | Chloé Petit |
| `client1@assurflow.fr` | `Client123!` | Client | David Moreau |
| `client2@assurflow.fr` | `Client123!` | Client | Emma Garcia |
| `client3@assurflow.fr` | `Client123!` | Client | Farid Benali |
| `client4@assurflow.fr` | `Client123!` | Client | Lucas Bernard |
| `client5@assurflow.fr` | `Client123!` | Client | Camille Dubois |
| `client6@assurflow.fr` | `Client123!` | Client | Hugo Lambert |
| `client7@assurflow.fr` | `Client123!` | Client | Léa Rousseau |
| `client8@assurflow.fr` | `Client123!` | Client | Thomas Fontaine |
| `client9@assurflow.fr` | `Client123!` | Client | Sarah Chevalier |
| `client10@assurflow.fr` | `Client123!` | Client | Mathieu Girard |
| `client11@assurflow.fr` | `Client123!` | Client | Inès Mercier |
| `client12@assurflow.fr` | `Client123!` | Client | Julien Faure |
| `client13@assurflow.fr` | `Client123!` | Client | Manon André |
| `client14@assurflow.fr` | `Client123!` | Client | Antoine Lefèvre |
| `client15@assurflow.fr` | `Client123!` | Client | Nora Haddad |

Ils arrivent avec des données de démonstration (migration `V8__demo_donnees.sql`), datées par rapport
au jour du premier lancement : 30 contrats dans tous les statuts (dont des renouvellements et des
contrats à renouveler), leurs échéances sur 12 mois (payées, en attente, en retard, annulées) et
20 sinistres à toutes les étapes, avec leur historique et des commentaires.

## Problèmes fréquents

### Tomcat a démarré mais la page répond 404

Tomcat affiche « Server startup » même quand l'application n'a pas pu démarrer. Lire les logs
(`logs/catalina.out`, ou `docker compose logs app` avec Docker). Si vous y trouvez

```text
Démarrage impossible : base de données jdbc:postgresql://localhost:5432/assurflow injoignable ou schéma invalide
```

la base est injoignable. Vérifier que PostgreSQL est démarré, que l'utilisateur et la base ont été
créés (voir [Base de données](#base-de-données)) et que `DB_URL`, `DB_USER` et `DB_PASSWORD`
correspondent à ces valeurs. Corriger, puis redémarrer Tomcat.

### Avertissement `buildx` pendant `docker compose up --build`

Avec Docker Engine installé depuis les paquets d'une distribution Linux, le build peut afficher

```text
Docker Compose is configured to build using Bake, but buildx isn't installed
```

Ce n'est pas une erreur : Compose utilise alors le builder classique et l'application se construit
normalement. Pour faire disparaître le message, installer le plugin `docker-buildx` (paquet
`docker-buildx` ou `docker-buildx-plugin` selon la distribution).

### Le port 8080 est déjà utilisé

Tomcat (ou Docker) ne démarre pas et les logs contiennent

```text
Failed to initialize component [Connector["http-nio-8080"]]
Caused by: java.net.BindException: Address already in use
```

Trouver le programme qui occupe le port, puis l'arrêter :

| Système | Commande |
|---|---|
| Linux | `ss -ltnp \| grep 8080` |
| macOS | `lsof -i :8080` |
| Windows | `netstat -ano \| findstr :8080` |

Sinon, changer le port : dans `conf/server.xml` de Tomcat (`<Connector port="8080" …>`), ou avec
Docker dans `docker-compose.yml` (remplacer `"8080:8080"` par `"8081:8080"`, par exemple). L'adresse
d'ouverture change en conséquence.

### `javax` ou `jakarta` : Tomcat 9 ne convient pas

L'application utilise l'API `jakarta.*` (Servlet 6), disponible à partir de Tomcat 10. Sur Tomcat 9,
qui utilise encore `javax.*`, elle ne démarre pas : les logs contiennent

```text
One or more Filters failed to start
Context [/assurflow] startup failed due to previous errors
```

et la page répond 404. Installer Tomcat 10.1.

## Documentation

- [Document de conception et d'organisation](docs/conception/2026-10-23-design.md)
- [Diagramme de classes](docs/conception/diagramme-classes.md) ([version PNG](docs/conception/diagramme-classes.png))
- [Scénario de la démonstration finale](docs/demo.md)
- [Journal des modifications](CHANGELOG.md)
- [Règles de contribution](CONTRIBUTING.md)

## Équipe

| Membre | GitHub |
|---|---|
| Rayân Mouahid (chef de projet) | [rmouahid](https://github.com/rmouahid) |
| Ayman Hafid | [Amon0515](https://github.com/Amon0515) |
| Sofiane Hoummass | [sofianehms](https://github.com/sofianehms) |
| Hicham Tougri | [HichamTougri](https://github.com/HichamTougri) |
| cryyterium | [cryyterium](https://github.com/cryyterium) |
