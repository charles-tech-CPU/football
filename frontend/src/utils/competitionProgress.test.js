import { describe, expect, it } from 'vitest'
import { leagueRound, roundsLeft, seasonEndChecklist } from './competitionProgress.js'

describe('leagueRound', () => {
  it('numero des journees "J12", null pour les autres tours', () => {
    expect(leagueRound({ roundLabel: 'J12' })).toBe(12)
    expect(leagueRound({ roundLabel: 'Barrage (a determiner : 3E-6E)' })).toBeNull()
    expect(leagueRound({ roundLabel: null })).toBeNull()
  })
})

describe('roundsLeft', () => {
  it('journees restantes, barrages comptant pour une de plus', () => {
    expect(roundsLeft({ rounds: 2, otherRounds: 3 })).toBe(3)
    expect(roundsLeft({ rounds: 1, otherRounds: 0 })).toBe(1)
    expect(roundsLeft(null)).toBe(0)
  })
})

describe('seasonEndChecklist', () => {
  const progress = { late: 0, calendar: { firstMissing: null }, playoffs: 0, pendingPlayoffs: 0 }

  it('retards, calendrier, barrages a completer puis classement final', () => {
    const todo = seasonEndChecklist(
      { late: 2, calendar: { firstMissing: 29 }, playoffs: 1, pendingPlayoffs: 1 },
      { barrageSlots: 0 }
    )

    expect(todo).toEqual([
      '2 matchs en retard à saisir ou à reprogrammer',
      'Calendrier à compléter (dates / horaires) à partir de la J29',
      'Barrages : 1 match encore « A DETERMINER », à compléter avec les qualifiés',
      'Classement final : vérifier le champion, les places européennes et la relégation, puis clôturer la saison (onglet Classement)'
    ])
  })

  it('place de barrage prevue sans aucun match saisi', () => {
    const todo = seasonEndChecklist(progress, { barrageSlots: 1 })

    expect(todo[0]).toBe('Barrages : 1 place de barrage prévue, aucun match saisi')
  })

  it('tout est en ordre : seul le classement final reste a verifier', () => {
    expect(seasonEndChecklist(progress, { barrageSlots: 0 })).toHaveLength(1)
  })
})
