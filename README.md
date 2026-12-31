# Foot Results

Application de saisie et consultation de résultats de football européen (54 championnats, coupes nationales, Ligue des Champions / Europa League / Conference League). Backend Java / Spring Boot, frontend Vue 3, base PostgreSQL.

Projet **indépendant** du projet LoL (`lol-results`) : repo séparé, base de données séparée, ports différents (backend 8081, frontend 5174) pour pouvoir faire tourner les deux en parallèle si besoin.

## 1. Prérequis

Identiques au projet LoL : Java 21 (JDK), Maven, Node.js 20+/npm, PostgreSQL 14+, Git.

## 2. Principe du projet

- Les **matchs** (`match`) sont la seule source de vérité. `date`/`time` peuvent être vides (certains tours de coupe d'Europe n'ont pas de date exploitable dans le fichier source).
- Le **classement** (points, victoires/nuls/défaites, buts) n'est **pas stocké** : recalculé à la volée à partir des matchs `COMPLETED` d'une compétition de type `LEAGUE` (3 pts victoire, 1 pt nul, 0 pt défaite). N'a de sens que pour les championnats — pas pour les coupes, à élimination directe.
- Trois types de compétition (`CompetitionType`) : `LEAGUE` (championnat), `DOMESTIC_CUP` (coupe nationale), `CONTINENTAL_CUP` (LDC/EL/EC).
- Pas de "best of" comme au LoL : un match = un seul score aller (et un seul match retour distinct pour les confrontations européennes, stocké comme un deuxième match).

### Simplifications volontaires (v1)

- **`Team.country` et `Competition.country` sont du texte libre**, pas une table Pays normalisée : le fichier Excel utilise des libellés différents selon les feuilles (noms complets vs codes courts type "AZE"), réconcilier proprement aurait demandé un référentiel dédié. Consequence : un même club peut apparaître comme deux `Team` différents s'il joue à la fois en championnat et en coupe d'Europe avec un nom légèrement différent dans le fichier (ex: "PSG" vs "PARIS SAINT GERMAIN"). À fusionner manuellement via l'écran Équipes si besoin, ou à améliorer dans une prochaine version de l'import.
- **Coupes nationales** : seules les rencontres où le fichier donne déjà de vrais noms d'équipes (lignes `journee = "CUP"` dans le calendrier à plat, pour certains pays comme la Norvège ou le Belarus) sont importées, avec un round générique `"Coupe nationale"` (pas de tour précis disponible). Les tableaux de bracket en bas de chaque onglet pays (huitièmes/quarts...) sont des templates vides dans ton fichier actuel : rien à en importer pour l'instant.
- **Ligue des Champions / Europa League / Conference League** : seuls les **tours de qualification** (résultats aller/retour déjà connus) sont importés, comme deux matchs distincts par confrontation ("Aller"/"Retour"). La phase de ligue (36 clubs) et les tours à partir des seizièmes sont soit vides, soit dans un format de matrice pas assez fiable à parser automatiquement sans risque d'erreur — non importés en v1.
- **Sélections nationales** : hors périmètre v1 ; ajoutées ensuite (saison 2026-2027 via V105-V110, historique via V116-V123, voir section 7 bis).
- **Playoffs promotion/relégation et barrages de qualification européenne** ("BARRAGE"/"B EUR" dans le calendrier) : les "équipes" y sont en réalité des positions au classement ("3e", "9e") ou des renvois ("vainqueur du match 1"), pas des noms de clubs — non importés, pas exploitables sans logique de résolution des positions finales.

Tout ce qui n'est pas importé reste **saisissable manuellement via l'appli** (l'écran de saisie ne fait aucune différence entre un match importé et un match ajouté à la main).

## 3. Base de données

```bash
psql -U postgres
```

```sql
CREATE USER foot_user WITH PASSWORD 'foot_password';
CREATE DATABASE foot_results OWNER foot_user;
\q
```

## 4. Git

```bash
cd foot-results
git init
git add .
git commit -m "Scaffold initial : backend Spring Boot, frontend Vue 3, import Excel"
```

## 5. Backend (Spring Boot)

```bash
cd backend
mvn spring-boot:run
```

Flyway applique automatiquement `V1__init.sql` (schéma) puis `V2__seed_data.sql` (données importées de ton Excel : 982 équipes, 70 compétitions, 11 289 matchs). L'API démarre sur `http://localhost:8081`.

| Méthode | URL | Description |
|---|---|---|
| GET | `/api/competitions` | Liste des compétitions |
| POST | `/api/competitions` | Créer une compétition |
| GET | `/api/teams?country=France` | Liste des équipes (filtre pays optionnel) |
| POST | `/api/teams` | Créer une équipe |
| GET | `/api/matches?competitionId=1` | Matchs d'une compétition |
| POST | `/api/matches` | Créer un match |
| PUT | `/api/matches/{id}` | Modifier un match (score) |
| GET | `/api/standings?competitionId=1` | Classement recalculé (LEAGUE uniquement) |
| GET | `/api/head-to-head?competitionId=1` | Tête-à-tête recalculé |
| GET | `/api/teams/{id}/head-to-head?opponentId=2` | Bilan de toutes les confrontations entre deux équipes |
| GET | `/api/international-ranking` | Classement mondial Elo des sélections, recalculé à chaque appel |
| GET | `/api/stats/leagues` | Statistiques de tous les championnats de la saison réunis, et bilan de chacun |
| GET | `/api/palmares/scopes` | Pays (et « Europe ») ayant un palmarès |
| GET | `/api/palmares?scope=France` | Palmarès historique : champion, 2e, 3e, vainqueur de la coupe (ou des coupes d'Europe) |

Le palmarès (table `honour`, V124/V125) est généré par `import/palmares.py` à partir de Wikipédia : `python palmares.py fetch <cache>`, export des clubs de l'appli (`psql -At -F '|' -c "select name, country from team" > clubs.txt`, pour relier chaque nom au logo du club), puis `python palmares.py sql <cache> clubs.txt backend/src/main/resources/db/migration/V125__palmares_historique.sql`.

⚠️ Comme pour le projet LoL, **je n'ai pas pu compiler ce backend** dans mon bac à sable (Maven Central bloqué). J'ai en revanche validé le schéma et l'intégralité des ~13 000 lignes SQL générées directement via `psql` (aucune erreur). Le premier `mvn spring-boot:run` chez toi reste le vrai test pour la partie Java elle-même.

## 6. Frontend (Vue 3)

```bash
cd frontend
npm install
npm run dev
```

Démarre sur `http://localhost:5174`, appelle l'API sur `http://localhost:8081` (CORS déjà configuré). Écrans : compétitions (avec filtre par type et recherche — utile avec 70 compétitions), détail d'une compétition (matchs + classement, filtre par journée/tour), équipes (avec recherche — utile avec ~1000 équipes).

## 7. Importer les données de ton Excel

```bash
cd import
pip install -r requirements.txt
python3 import_excel.py /chemin/vers/FOOT_2027.xlsx > ../backend/src/main/resources/db/migration/V2__seed_data.sql
```

Le `V2__seed_data.sql` fourni a déjà été généré et validé (voir section 2 pour le détail de ce qui est importé ou non). Le script est commenté en tête de fichier avec le détail exact des sources utilisées et des limitations.

**Si tu relances l'import après avoir modifié l'Excel** : régénère `V2__seed_data.sql` avant le tout premier démarrage. Une fois la base initialisée, Flyway ne rejoue pas une migration déjà appliquée — ajoute une `V3__...sql` pour des changements ultérieurs plutôt que de modifier `V2` après coup.

## 7 bis. Historique des compétitions de sélections

Les migrations `V116` à `V123` (une par famille : Coupe du monde, Euro, Copa América, CAN, Coupe d'Asie, Gold Cup, Ligues des Nations UEFA et Concacaf) contiennent environ 6 000 matchs des éditions 2016 à 2026, phases finales **et** qualifications. Elles sont générées par `import/international_history.py` :

```bash
cd import
curl -LO https://raw.githubusercontent.com/martj42/international_results/master/results.csv
curl -LO https://raw.githubusercontent.com/martj42/international_results/master/shootouts.csv
python3 international_history.py results.csv shootouts.csv ../backend/src/main/resources/db/migration
```

- Source des résultats : jeu de données [international_results](https://github.com/martj42/international_results) (compilé depuis Wikipédia/RSSSF). Lettres des groupes, scores des tirs au but et scores officiels des matchs donnés sur tapis vert : Wikipédia (`import/international_history_data.py`).
- Le découpage de chaque édition en phases est décrit dans `international_history_data.py` ; le script vérifie que chaque groupe reconstitué est un mini-championnat complet et refuse d'écrire quoi que ce soit en cas d'anomalie.
- Limite : les matchs gagnés par forfait sans être joués ne figurent pas dans la source (ex. Japon–Corée du Nord, qualifs CdM 2026), ils manquent donc aux classements concernés.
- Le groupe d'un match est porté par `match.group_name` (V115) : une équipe peut jouer plusieurs phases de groupes d'une même compétition, et les tours à élimination directe ne comptent dans aucun classement.

## 7 ter. Import nocturne FlashScore et pronostics

- **Import FlashScore** (`service/flashscore`, V141) : chaque nuit à 1h (heure de Paris, `NightlyJobs`), lecture des pages publiques `…/calendrier/` de FlashScore pour les 54 championnats et les 3 coupes d'Europe (`flashscore_source`), 3 s entre deux pages. Jamais de score importé, jamais d'appel à FlashScore au chargement d'une page. Un match sans date ou non retouché depuis le dernier import est mis à jour directement ; un match modifié à la main donne une proposition à valider dans l'écran **Calendrier → Mises à jour FlashScore** (`/flashscore`), qui montre aussi le journal du dernier import et permet d'associer les clubs non reconnus. Un match n'est créé que si les deux clubs sont reconnus, la journée connue, le match à venir et l'affiche absente du calendrier — ou rejouée lors d'un tour suivant (championnats à 3 ou 4 tours : les deux clubs sont libres à cette journée et le calendrier d'au moins l'un des deux s'arrête avant). Championnat scindé (V142) : `flashscore_source.ignored_group` écarte un groupe de phase 2 (Moldavie : relégation, mêlée à la D2) et `regular_rounds` numérote l'autre à la suite de la saison régulière (J22…). Réglages : `flashscore.base-url`, `flashscore.delay-ms`.
- **Pronostics** (`LeagueElo`, `MatchPredictionService`, V140) : Elo par championnat recalculé sur la saison (départ : saison précédente ramenée aux 2/3 vers 1500), probabilités victoire / nul / défaite affichées dans le calendrier et les résultats ; figés dès que le match est joué ou que son jour arrive, à partir des seuls résultats des jours précédents. Taux de réussite : Statistiques → Pronostics.

## 8. Pistes d'évolution (hors v1)

- Référentiel Pays normalisé (au lieu du texte libre), pour fiabiliser le rapprochement des équipes entre championnat et coupes d'Europe.
- Import de la phase de ligue LDC/EL/EC et des tours à partir des seizièmes, une fois qu'ils seront renseignés dans ton fichier.
- Import des coupes nationales à partir des tableaux de bracket par pays, une fois ceux-ci remplis.
- Playoffs promotion/relégation et barrages de qualification européenne (nécessite de résoudre les positions finales de classement avant de connaître les équipes).
- Import des onglets **"UEFA"** et **"PAYS"** du fichier Excel, pour reconstituer le classement des clubs et le classement des pays (coefficient UEFA) : reprendre tel quel le contenu de ces feuilles (mêmes lignes, mêmes colonnes que dans le fichier).
  - La colonne **PTS 2027** (saison en cours) ne doit pas être figée à la valeur importée : elle doit se recalculer dynamiquement en ajoutant les points gagnés au fil des matchs saisis en **phase de ligue** LDC / Europa League / Conference League — victoire = **2 pts**, nul = **1 pt**, défaite = 0 pt — au total de départ repris du fichier Excel.
  - Ce recalcul doit s'appliquer aux **deux** classements : celui des clubs et celui des pays (UEFA).
  - Même code couleur que dans l'onglet **PAYS** actuel du fichier, par ligne : **bleu** = pays encore représenté en Ligue des Champions, **orange** = encore représenté en Europa League, **jaune** = encore représenté en Conference League, **rouge** = plus aucun représentant du pays dans une coupe d'Europe.
- Filtrer la liste des clubs proposée à la saisie d'un match selon le pays de la compétition sélectionnée (ex : pour un match de coupe d'Albanie, ne proposer que les clubs albanais) au lieu de la liste complète des ~1000 équipes.

## Structure du repo

```
foot-results/
├── backend/    Spring Boot (Java 21, Maven, PostgreSQL, Flyway)
├── frontend/   Vue 3 + Vite
├── import/     Script Python de conversion Excel → SQL
└── README.md
```
