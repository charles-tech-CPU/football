-- Import nocturne des dates / horaires / reports depuis les pages publiques "calendrier" de
-- FlashScore (cf. flashscore.FlashscoreImportService). Jamais d'import de score.

-- Page FlashScore de chaque competition suivie, par code de competition (stable d'une saison a
-- l'autre : la saison la plus recente non cloturee est mise a jour).
CREATE TABLE flashscore_source (
    competition_code VARCHAR(40) PRIMARY KEY,
    path             VARCHAR(200) NOT NULL,
    enabled          BOOLEAN NOT NULL DEFAULT TRUE
);

-- Club FlashScore (identifiant de participant) <-> club de l'appli : reconnu automatiquement
-- (nom identique) ou associe a la main depuis l'ecran d'import.
CREATE TABLE flashscore_team (
    flashscore_id   VARCHAR(16) PRIMARY KEY,
    flashscore_name VARCHAR(120) NOT NULL,
    team_id         BIGINT NOT NULL REFERENCES team (id) ON DELETE CASCADE
);

-- Match FlashScore <-> match de l'appli, avec les dernieres valeurs synchronisees : si le match
-- a encore ces valeurs, il n'a pas ete modifie a la main et peut etre mis a jour directement ;
-- sinon le changement est propose (flashscore_proposal).
CREATE TABLE flashscore_match (
    flashscore_id VARCHAR(16) PRIMARY KEY,
    match_id      BIGINT NOT NULL UNIQUE REFERENCES match (id) ON DELETE CASCADE,
    synced_date   DATE,
    synced_time   TIME,
    synced_status VARCHAR(20)
);

-- Une execution de l'import (nuit ou lancement manuel).
CREATE TABLE flashscore_run (
    id            BIGSERIAL PRIMARY KEY,
    started_at    TIMESTAMP NOT NULL,
    finished_at   TIMESTAMP,
    status        VARCHAR(20) NOT NULL,
    pages_ok      INTEGER NOT NULL DEFAULT 0,
    pages_failed  INTEGER NOT NULL DEFAULT 0,
    updated       INTEGER NOT NULL DEFAULT 0,
    created       INTEGER NOT NULL DEFAULT 0,
    proposed      INTEGER NOT NULL DEFAULT 0
);

-- Journal d'une execution : ce qui a change et ce qui a coince.
CREATE TABLE flashscore_log (
    id              BIGSERIAL PRIMARY KEY,
    run_id          BIGINT NOT NULL REFERENCES flashscore_run (id) ON DELETE CASCADE,
    kind            VARCHAR(30) NOT NULL,
    competition_id  BIGINT REFERENCES competition (id) ON DELETE SET NULL,
    match_id        BIGINT REFERENCES match (id) ON DELETE SET NULL,
    flashscore_id   VARCHAR(16),
    flashscore_name VARCHAR(120),
    message         VARCHAR(500) NOT NULL
);
CREATE INDEX flashscore_log_run ON flashscore_log (run_id);

-- Changement propose pour un match modifie a la main (ecran "Mises a jour FlashScore").
CREATE TABLE flashscore_proposal (
    id         BIGSERIAL PRIMARY KEY,
    match_id   BIGINT NOT NULL REFERENCES match (id) ON DELETE CASCADE,
    old_date   DATE,
    old_time   TIME,
    old_status VARCHAR(20) NOT NULL,
    new_date   DATE,
    new_time   TIME,
    new_status VARCHAR(20) NOT NULL,
    state      VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    decided_at TIMESTAMP
);
CREATE INDEX flashscore_proposal_state ON flashscore_proposal (state);

INSERT INTO flashscore_source (competition_code, path) VALUES
    ('ALBANIE', '/football/albanie/abissnet-superiore/'),
    ('ALLEMAGNE', '/football/allemagne/bundesliga/'),
    ('ANDORRE', '/football/andorre/primera-divisio/'),
    ('ANGLETERRE', '/football/angleterre/premier-league/'),
    ('ARMENIE', '/football/armenie/premier-league/'),
    ('AUTRICHE', '/football/autriche/bundesliga/'),
    ('AZERBAIDJAN', '/football/azerbaidjan/topaz-premier-league/'),
    ('BELARUS', '/football/bielorussie/vysshaya-liga/'),
    ('BELGIQUE', '/football/belgique/pro-league/'),
    ('BOSNIE', '/football/bosnie-herzegovine/wwin-liga-bih/'),
    ('BULGARIE', '/football/bulgarie/efbet-league/'),
    ('CHYPRE', '/football/chypre/cyprus-league/'),
    ('CROATIE', '/football/croatie/hnl/'),
    ('DANEMARK', '/football/danemark/superliga/'),
    ('ECOSSE', '/football/ecosse/premiership/'),
    ('EIRE', '/football/irlande/premier-division/'),
    ('ESPAGNE', '/football/espagne/laliga/'),
    ('ESTONIE', '/football/estonie/meistriliiga/'),
    ('FINLANDE', '/football/finlande/veikkausliiga/'),
    ('FRANCE', '/football/france/ligue-1/'),
    ('GALLES', '/football/pays-de-galles/cymru-premier/'),
    ('GEORGIE', '/football/georgie/crystalbet-erovnuli-liga/'),
    ('GIBRALTAR', '/football/gibraltar/national-league/'),
    ('GRECE', '/football/grece/super-league/'),
    ('HONGRIE', '/football/hongrie/nb-i/'),
    ('ILES FEROE', '/football/iles-feroe/premier-league/'),
    ('IRLANDE NORD', '/football/irlande-du-nord/nifl-premiership/'),
    ('ISLANDE', '/football/islande/besta-deild-karla/'),
    ('ISRAEL', '/football/israel/premier-league/'),
    ('ITALIE', '/football/italie/serie-a/'),
    ('KAZAKHSTAN', '/football/kazakhstan/premier-league/'),
    ('KOSOVO', '/football/kosovo/superliga/'),
    ('LETTONIE', '/football/lettonie/virsliga/'),
    ('LITUANIE', '/football/lituanie/toplyga/'),
    ('LUXEMBOURG', '/football/luxembourg/bgl-ligue/'),
    ('MACEDOINE', '/football/macedoine-du-nord/1-mfl/'),
    ('MALTE', '/football/malte/premier-league/'),
    ('MOLDAVIE', '/football/moldavie/super-liga/'),
    ('MONTENEGRO', '/football/montenegro/prva-crnogorska-liga/'),
    ('NORVEGE', '/football/norvege/eliteserien/'),
    ('PAYS-BAS', '/football/pays-bas/eredivisie/'),
    ('POLOGNE', '/football/pologne/ekstraklasa/'),
    ('PORTUGAL', '/football/portugal/liga-portugal/'),
    ('ROUMANIE', '/football/roumanie/superliga/'),
    ('RUSSIE', '/football/russie/premier-league/'),
    ('SAN MARIN', '/football/saint-marin/campionato-sammarinese/'),
    ('SERBIE', '/football/serbie/super-liga/'),
    ('SLOVAQUIE', '/football/slovaquie/nike-liga/'),
    ('SLOVENIE', '/football/slovenie/prva-liga/'),
    ('SUEDE', '/football/suede/allsvenskan/'),
    ('SUISSE', '/football/suisse/raiffeisen-super-league/'),
    ('TCHEQUIE', '/football/republique-tcheque/chance-liga/'),
    ('TURQUIE', '/football/turquie/super-lig/'),
    ('UKRAINE', '/football/ukraine/premier-league/'),
    ('LDC', '/football/europe/ligue-des-champions/'),
    ('EL', '/football/europe/ligue-europa/'),
    ('EC', '/football/europe/ligue-conference/');
