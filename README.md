# AssurFlow — version J2EE

[![CI](https://github.com/rmouahid/assurflow-j2ee/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/rmouahid/assurflow-j2ee/actions/workflows/ci.yml)

Plateforme web de gestion d'assurance : clients, contrats, garanties,
sinistres, paiements, assistant IA et tableau de bord.
Projet J2EE (ING2 GSI, 2026-2027).

Stack : Java 21, Servlets/JSP, Hibernate 6, JDBC, PostgreSQL 16, Flyway,
Apache Tomcat 10.1, Bootstrap 5, Chart.js.

La version Spring Boot vit dans le dépôt
[assurflow-spring](https://github.com/rmouahid/assurflow-spring).

> **Projet en construction.** Les instructions de lancement, les captures et
> les comptes de démo arriveront avec le socle technique.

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

### Comptes de démo

Ils sont créés au premier démarrage, sur une base vide.

| E-mail | Mot de passe | Rôle | Prénom Nom |
|---|---|---|---|
| `admin@assurflow.fr` | `Admin123!` | Administrateur | Alice Martin |
| `agent1@assurflow.fr` | `Agent123!` | Agent | Bruno Leroy |
| `agent2@assurflow.fr` | `Agent123!` | Agent | Chloé Petit |
| `client1@assurflow.fr` | `Client123!` | Client | David Moreau |
| `client2@assurflow.fr` | `Client123!` | Client | Emma Garcia |
| `client3@assurflow.fr` | `Client123!` | Client | Farid Benali |

### Arrêter, relancer, remettre à zéro

| Commande | Effet |
|---|---|
| `docker compose down` | Arrête et supprime les conteneurs ; la base et les fichiers déposés sont conservés. |
| `docker compose up` | Relance l'application avec les données conservées. |
| `docker compose up --build` | Reconstruit l'application après une modification du code. |
| `docker compose down -v` | Supprime aussi la base et les fichiers déposés : au prochain `up`, tout repart de zéro, avec les comptes de démo. |

## Documentation

- [Document de conception et d'organisation](docs/conception/2026-10-23-design.md)
- [Règles de contribution](CONTRIBUTING.md)
