// Impact au classement d'une saisie de score : position et points avant / apres des seules
// equipes des matchs valides (encart affiche sur la page de saisie, cf. useStandingsImpact).

const LEAGUE_ROUND = /^J\d+$/
const PLAYOFF = /barrage/i
const LEAGUE_PHASE = /phase de ligue/i

// Classement concerne par un match : { key, competitionId, round, competitionName }, ou null
// quand le match ne compte dans aucun classement (coupe a elimination directe, barrage...).
//   - championnat : tout sauf les barrages ;
//   - selections : matchs de groupe (J1, J2...) ;
//   - coupe d'Europe : phase de ligue (classement de cette seule phase).
export function standingsScope(match) {
  const round = match.roundLabel ?? ''
  switch (match.competitionType) {
    case 'LEAGUE':
      return PLAYOFF.test(round) ? null : scope(match, null)
    case 'INTERNATIONAL':
      return LEAGUE_ROUND.test(round) ? scope(match, null) : null
    case 'CONTINENTAL_CUP':
      return LEAGUE_PHASE.test(round) ? scope(match, 'PHASE DE LIGUE') : null
    default:
      return null
  }
}

function scope(match, round) {
  return {
    key: `${match.competitionId}|${round ?? ''}`,
    competitionId: match.competitionId,
    round,
    competitionName: match.competitionName ?? ''
  }
}

// Classements a charger pour un lot de matchs (un par competition / phase, sans doublon).
export function scopesFor(matches) {
  const byKey = new Map()
  for (const m of matches) {
    const s = standingsScope(m)
    if (s && !byKey.has(s.key)) byKey.set(s.key, s)
  }
  return [...byKey.values()]
}

// Ligne d'une equipe et son rang dans son groupe (groupe du match s'il en porte un, sinon le
// groupe de l'equipe). Rang null tant que personne du groupe n'a joue (ordre alphabetique).
export function positionOf(rows, teamId, groupName = null) {
  const row = rows.find(r => r.teamId === teamId && (groupName == null || r.group === groupName))
    ?? rows.find(r => r.teamId === teamId)
  if (!row) return null
  const group = rows.filter(r => (r.group ?? null) === (row.group ?? null))
  const started = group.some(r => r.played > 0)
  return { row, rank: started ? group.indexOf(row) + 1 : null }
}

// Bilan avant / apres pour un lot de matchs enregistres.
//   before / after : Map cle de classement -> lignes du classement
// Renvoie [{ key, competitionName, teams: [{ teamId, teamName, teamLogoPath, teamCountry,
// rankBefore, rankAfter, pointsBefore, pointsAfter }] }], une entree par classement touche,
// les equipes dans l'ordre des matchs (sans doublon).
export function computeImpact(matches, before, after) {
  const groups = new Map()
  for (const m of matches) {
    const s = standingsScope(m)
    if (!s || !after.has(s.key)) continue
    let entry = groups.get(s.key)
    if (!entry) {
      entry = { key: s.key, competitionName: s.competitionName, teams: [], seen: new Set() }
      groups.set(s.key, entry)
    }
    for (const teamId of [m.team1Id, m.team2Id]) {
      if (entry.seen.has(teamId)) continue
      const now = positionOf(after.get(s.key), teamId, m.groupName)
      if (!now) continue
      const then = positionOf(before.get(s.key) ?? [], teamId, m.groupName)
      entry.seen.add(teamId)
      entry.teams.push({
        teamId,
        teamName: now.row.teamName,
        teamLogoPath: now.row.teamLogoPath,
        teamCountry: now.row.teamCountry,
        rankBefore: then?.rank ?? null,
        rankAfter: now.rank,
        pointsBefore: then?.row.points ?? 0,
        pointsAfter: now.row.points
      })
    }
  }
  return [...groups.values()]
    .filter(g => g.teams.length)
    .map(({ key, competitionName, teams }) => ({ key, competitionName, teams }))
}

// Sens du mouvement : 'up' (places gagnees), 'down', 'same'.
export function rankTrend(rankBefore, rankAfter) {
  if (rankBefore == null || rankAfter == null || rankBefore === rankAfter) return 'same'
  return rankAfter < rankBefore ? 'up' : 'down'
}
