import { formatShortDate } from './format.js'

// Forme d'un club (fiche club, classements, matchs a venir) : icone, libelle et info-bulle de chaque match, totaux de buts.

export const FORM_ICONS = { W: '✓', D: '=', L: '✗' }
export const FORM_WORDS = { W: 'Victoire', D: 'Nul', L: 'Défaite' }

// Score du match dans le sens domicile - exterieur, tirs au but compris : "PSG 2-1 OM (t.a.b. 4-3)".
export function formScoreLine(f, teamName) {
  const [home, away] = f.home ? [teamName, f.opponentName] : [f.opponentName, teamName]
  const [g1, g2] = f.home ? [f.goalsFor, f.goalsAgainst] : [f.goalsAgainst, f.goalsFor]
  let line = `${home} ${g1}-${g2} ${away}`
  if (f.penaltiesFor != null && f.penaltiesAgainst != null) {
    const [p1, p2] = f.home ? [f.penaltiesFor, f.penaltiesAgainst] : [f.penaltiesAgainst, f.penaltiesFor]
    line += ` (t.a.b. ${p1}-${p2})`
  }
  return line
}

// Info-bulle : "Victoire · sam. 18 oct. · Ligue 1 · PSG 2-1 OM".
export function formTooltip(f, teamName) {
  return [FORM_WORDS[f.result], formatShortDate(f.date), f.competitionName, formScoreLine(f, teamName)]
    .filter(Boolean)
    .join(' · ')
}

// L'API donne la forme du plus recent au plus ancien : ordre inverse, sans toucher a l'original.
export function inChronologicalOrder(form) {
  return form.toReversed()
}

// Bilan des matchs de la forme : victoires / nuls / defaites et buts marques / encaisses.
export function formTotals(form) {
  const totals = { W: 0, D: 0, L: 0, goalsFor: 0, goalsAgainst: 0 }
  for (const f of form) {
    totals[f.result]++
    totals.goalsFor += f.goalsFor
    totals.goalsAgainst += f.goalsAgainst
  }
  return totals
}
