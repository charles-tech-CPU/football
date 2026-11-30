-- Pronostics maison (Elo par championnat, cf. MatchPredictionService) figes avant le match :
-- une ligne par match de championnat, calculee uniquement a partir des matchs joues les jours
-- precedents. Les equipes sont gardees pour detecter un pronostic devenu caduc (club change,
-- inversion domicile / exterieur) : il est alors recalcule.
CREATE TABLE match_prediction (
    match_id      BIGINT PRIMARY KEY REFERENCES match (id) ON DELETE CASCADE,
    home_team_id  BIGINT NOT NULL REFERENCES team (id) ON DELETE CASCADE,
    away_team_id  BIGINT NOT NULL REFERENCES team (id) ON DELETE CASCADE,
    home_win      DOUBLE PRECISION NOT NULL,
    draw          DOUBLE PRECISION NOT NULL,
    away_win      DOUBLE PRECISION NOT NULL,
    home_elo      INTEGER NOT NULL,
    away_elo      INTEGER NOT NULL,
    frozen_at     TIMESTAMP NOT NULL
);
