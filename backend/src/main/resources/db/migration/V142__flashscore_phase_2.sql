-- Championnats scindes dont la page FlashScore melange plusieurs groupes de phase 2
-- ("MOLDAVIE: Super Liga - Groupe Relégation") et dont les journees y repartent a 1.
-- ignored_group  : groupe a ne pas importer (texte contenu dans le nom du groupe, sans accents ni casse) ;
-- regular_rounds : nombre de journees de la saison reguliere, ajoute au numero des journees de phase 2.
ALTER TABLE flashscore_source ADD COLUMN ignored_group VARCHAR(80);
ALTER TABLE flashscore_source ADD COLUMN regular_rounds INTEGER;

-- Moldavie : seul le groupe championnat (6 premiers) est suivi ; le groupe de relegation oppose les
-- 2 derniers a des clubs de D2. 8 clubs en 3 tours = 21 journees : la phase 2 commence en J22.
UPDATE flashscore_source SET ignored_group = 'relegation', regular_rounds = 21 WHERE competition_code = 'MOLDAVIE';
