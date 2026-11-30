// Pronostics maison (Elo par championnat, cf. MatchPredictionService cote backend).

// Pourcentages entiers des trois issues, de somme 100 (methode du plus fort reste).
export function percentages(p) {
  const raw = [p.homeWin, p.draw, p.awayWin].map(v => v * 100)
  const floors = raw.map(Math.floor)
  let missing = 100 - floors.reduce((a, b) => a + b, 0)
  const order = raw.map((v, i) => [v - floors[i], i]).sort((a, b) => b[0] - a[0])
  for (const [, i] of order) {
    if (missing <= 0) break
    floors[i]++
    missing--
  }
  return { home: floors[0], draw: floors[1], away: floors[2] }
}

// Issue mise en avant : "73% PSG", ou "31% nul" quand le nul est le plus probable.
export function favoriteLabel(p, team1Name, team2Name) {
  const pct = percentages(p)
  if (p.predicted === 'AWAY') return `${pct.away}% ${team2Name}`
  if (p.predicted === 'DRAW') return `${pct.draw}% nul`
  return `${pct.home}% ${team1Name}`
}

// Info-bulle detaillee.
export function predictionTitle(p, team1Name, team2Name) {
  const pct = percentages(p)
  const lines = [
    `Pronostic${p.frozen ? ' (figé avant le match)' : ''} :`,
    `${team1Name} ${pct.home} % · nul ${pct.draw} % · ${team2Name} ${pct.away} %`,
    `Elo : ${team1Name} ${p.homeElo} · ${team2Name} ${p.awayElo}`
  ]
  if (p.correct === true) lines.push('✓ Pronostic juste')
  if (p.correct === false) lines.push('✗ Pronostic manqué')
  return lines.join('\n')
}

// Championnats des matchs affiches (seuls a avoir un pronostic).
export function leagueIdsOf(matches) {
  return [...new Set(matches.filter(m => m.competitionType === 'LEAGUE').map(m => m.competitionId))]
}
