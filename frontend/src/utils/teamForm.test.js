import { describe, expect, it } from 'vitest'
import { formScoreLine, formTooltip, formTotals, inChronologicalOrder } from './teamForm.js'

const homeWin = { result: 'W', goalsFor: 2, goalsAgainst: 1, home: true, opponentName: 'OM', date: '2026-10-18', competitionName: 'Ligue 1' }
const awayDraw = {
  result: 'D', goalsFor: 1, goalsAgainst: 1, penaltiesFor: 4, penaltiesAgainst: 3,
  home: false, opponentName: 'Lens', date: null, competitionName: 'Coupe de France'
}

describe('teamForm', () => {
  it('score dans le sens domicile - exterieur', () => {
    expect(formScoreLine(homeWin, 'PSG')).toBe('PSG 2-1 OM')
    expect(formScoreLine({ ...homeWin, home: false }, 'PSG')).toBe('OM 1-2 PSG')
  })

  it('tirs au but du point de vue domicile', () => {
    expect(formScoreLine(awayDraw, 'PSG')).toBe('Lens 1-1 PSG (t.a.b. 3-4)')
  })

  it('info-bulle sans date manquante', () => {
    expect(formTooltip(homeWin, 'PSG')).toMatch(/^Victoire · .+ · Ligue 1 · PSG 2-1 OM$/)
    expect(formTooltip(awayDraw, 'PSG')).toBe('Nul · Coupe de France · Lens 1-1 PSG (t.a.b. 3-4)')
  })

  it('ordre chronologique sans modifier la forme reçue', () => {
    const form = [homeWin, awayDraw]
    expect(inChronologicalOrder(form)).toEqual([awayDraw, homeWin])
    expect(form).toEqual([homeWin, awayDraw])
  })

  it('totaux de la forme', () => {
    expect(formTotals([homeWin, awayDraw, { ...homeWin, result: 'L', goalsFor: 0, goalsAgainst: 3 }]))
      .toEqual({ W: 1, D: 1, L: 1, goalsFor: 3, goalsAgainst: 5 })
  })
})
