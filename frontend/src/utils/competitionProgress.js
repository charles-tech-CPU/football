// Etat d'avancement d'une competition pour les cards de l'onglet Competitions. Les compteurs
// (retards, calendrier, journees restantes, barrages) sont calcules par le backend pour toutes les
// competitions a la fois (GET /competitions/progress, cf. CompetitionProgressService).

// Numero de journee de championnat ("J12" -> 12) ; null pour les barrages, mini-championnats...
export function leagueRound(m) {
  const found = (m.roundLabel ?? '').match(/^J(\d+)$/)
  return found ? Number.parseInt(found[1], 10) : null
}

// Valeur de la pastille bleue : journees restantes, les barrages / tours hors journees comptant
// pour une de plus.
export function roundsLeft(remaining) {
  return remaining ? remaining.rounds + (remaining.otherRounds ? 1 : 0) : 0
}

// Seuil (pastille bleue) a partir duquel un championnat est signale en fin de saison.
export const SEASON_END_ROUNDS = 3

function plural(n, word) {
  return `${n} ${word}${n > 1 ? 's' : ''}`
}

// Ce qu'il reste a verifier sur un championnat en fin de saison (cf. SEASON_END_ROUNDS), deduit
// de son avancement : retards, calendrier a completer, barrages a preparer, puis classement final.
export function seasonEndChecklist({ late, calendar, playoffs, pendingPlayoffs }, competition) {
  const todo = []
  if (late) todo.push(`${plural(late, 'match')} en retard à saisir ou à reprogrammer`)
  if (calendar.firstMissing != null) {
    todo.push(`Calendrier à compléter (dates / horaires) à partir de la J${calendar.firstMissing}`)
  }
  if (pendingPlayoffs) {
    todo.push(`Barrages : ${plural(pendingPlayoffs, 'match')} encore « A DETERMINER », à compléter avec les qualifiés`)
  } else if (!playoffs && competition.barrageSlots > 0) {
    todo.push(`Barrages : ${plural(competition.barrageSlots, 'place')} de barrage prévue${competition.barrageSlots > 1 ? 's' : ''}, aucun match saisi`)
  }
  todo.push('Classement final : vérifier le champion, les places européennes et la relégation, puis clôturer la saison (onglet Classement)')
  return todo
}
