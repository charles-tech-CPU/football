import { describe, expect, it } from 'vitest'
import { favoriteLabel, leagueIdsOf, percentages, predictionTitle } from './predictions.js'

const p = { homeWin: 0.7349, draw: 0.1702, awayWin: 0.0949, homeElo: 1680, awayElo: 1450, predicted: 'HOME', frozen: false, correct: null }

describe('predictions', () => {
  it('pourcentages entiers de somme 100', () => {
    expect(percentages(p)).toEqual({ home: 73, draw: 17, away: 10 })
    const third = { homeWin: 1 / 3, draw: 1 / 3, awayWin: 1 / 3 }
    const pct = percentages(third)
    expect(pct.home + pct.draw + pct.away).toBe(100)
  })

  it('favori mis en avant', () => {
    expect(favoriteLabel(p, 'PSG', 'OM')).toBe('73% PSG')
    expect(favoriteLabel({ ...p, homeWin: 0.2, awayWin: 0.6, draw: 0.2, predicted: 'AWAY' }, 'PSG', 'OM')).toBe('60% OM')
    expect(favoriteLabel({ ...p, homeWin: 0.3, awayWin: 0.3, draw: 0.4, predicted: 'DRAW' }, 'PSG', 'OM')).toBe('40% nul')
  })

  it('info-bulle avec verdict', () => {
    const title = predictionTitle({ ...p, frozen: true, correct: false }, 'PSG', 'OM')
    expect(title).toContain('figé avant le match')
    expect(title).toContain('PSG 73 % · nul 17 % · OM 10 %')
    expect(title).toContain('✗ Pronostic manqué')
  })

  it('championnats seulement, sans doublon', () => {
    const matches = [
      { competitionId: 1, competitionType: 'LEAGUE' },
      { competitionId: 1, competitionType: 'LEAGUE' },
      { competitionId: 2, competitionType: 'DOMESTIC_CUP' },
      { competitionId: 3, competitionType: 'LEAGUE' }
    ]
    expect(leagueIdsOf(matches)).toEqual([1, 3])
  })
})
