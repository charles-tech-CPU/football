import { describe, expect, it } from 'vitest'
import { computeImpact, positionOf, rankTrend, scopesFor, standingsScope } from './standingsImpact.js'

const row = (teamId, teamName, points, played = 10, group = null) => ({ teamId, teamName, points, played, group })

const liga = { competitionId: 1, competitionName: 'Liga', competitionType: 'LEAGUE', roundLabel: 'J15' }

describe('standingsScope', () => {
  it('championnat hors barrages', () => {
    expect(standingsScope(liga)).toMatchObject({ key: '1|', competitionId: 1, round: null })
    expect(standingsScope({ ...liga, roundLabel: 'BARRAGE - Aller' })).toBeNull()
  })

  it('selections : seulement les matchs de groupe', () => {
    const m = { competitionId: 2, competitionType: 'INTERNATIONAL', roundLabel: 'J3' }
    expect(standingsScope(m)).not.toBeNull()
    expect(standingsScope({ ...m, roundLabel: 'Quart de finale' })).toBeNull()
  })

  it("coupe d'Europe : phase de ligue seulement", () => {
    const m = { competitionId: 3, competitionType: 'CONTINENTAL_CUP', roundLabel: 'PHASE DE LIGUE - J4' }
    expect(standingsScope(m)).toMatchObject({ key: '3|PHASE DE LIGUE', round: 'PHASE DE LIGUE' })
    expect(standingsScope({ ...m, roundLabel: '8E DE FINALE' })).toBeNull()
    expect(standingsScope({ competitionId: 4, competitionType: 'DOMESTIC_CUP', roundLabel: 'Finale' })).toBeNull()
  })

  it('un classement par competition, sans doublon', () => {
    expect(scopesFor([liga, { ...liga, roundLabel: 'J16' }, { ...liga, competitionId: 9 }])).toHaveLength(2)
  })
})

describe('positionOf', () => {
  it('rang dans le groupe de l equipe', () => {
    const rows = [row(1, 'A', 20, 10, 'Haut'), row(2, 'B', 18, 10, 'Haut'), row(3, 'C', 9, 10, 'Bas'), row(4, 'D', 5, 10, 'Bas')]
    expect(positionOf(rows, 4).rank).toBe(2)
    expect(positionOf(rows, 2).rank).toBe(2)
  })

  it('pas de rang avant le premier match du groupe', () => {
    expect(positionOf([row(1, 'A', 0, 0), row(2, 'B', 0, 0)], 2).rank).toBeNull()
  })

  it('equipe absente', () => {
    expect(positionOf([row(1, 'A', 3)], 7)).toBeNull()
  })
})

describe('computeImpact', () => {
  it('avant / apres des deux equipes du match uniquement', () => {
    const before = new Map([['1|', [row(10, 'Barcelone', 47), row(11, 'Real Madrid', 45), row(12, 'Atletico', 40)]]])
    const after = new Map([['1|', [row(11, 'Real Madrid', 48, 11), row(10, 'Barcelone', 47, 11), row(12, 'Atletico', 40)]]])
    const impact = computeImpact([{ ...liga, team1Id: 11, team2Id: 10 }], before, after)
    expect(impact).toHaveLength(1)
    expect(impact[0].competitionName).toBe('Liga')
    expect(impact[0].teams).toEqual([
      expect.objectContaining({ teamName: 'Real Madrid', rankBefore: 2, rankAfter: 1, pointsBefore: 45, pointsAfter: 48 }),
      expect.objectContaining({ teamName: 'Barcelone', rankBefore: 1, rankAfter: 2, pointsBefore: 47, pointsAfter: 47 })
    ])
  })

  it('bilan cumule : une equipe presente dans deux matchs ne figure qu une fois', () => {
    const rows = [row(1, 'A', 6), row(2, 'B', 3), row(3, 'C', 0)]
    const impact = computeImpact(
      [{ ...liga, team1Id: 1, team2Id: 2 }, { ...liga, team1Id: 3, team2Id: 1 }],
      new Map([['1|', rows]]),
      new Map([['1|', rows]])
    )
    expect(impact[0].teams.map(t => t.teamId)).toEqual([1, 2, 3])
  })

  it('rien pour un match de coupe', () => {
    const cup = { competitionId: 5, competitionType: 'DOMESTIC_CUP', roundLabel: 'Finale', team1Id: 1, team2Id: 2 }
    expect(computeImpact([cup], new Map(), new Map())).toEqual([])
  })

  it('equipe qui entre au classement : rang et points de depart vides', () => {
    const impact = computeImpact(
      [{ ...liga, team1Id: 1, team2Id: 2 }],
      new Map([['1|', []]]),
      new Map([['1|', [row(1, 'A', 3, 1), row(2, 'B', 0, 1)]]])
    )
    expect(impact[0].teams[0]).toMatchObject({ rankBefore: null, rankAfter: 1, pointsBefore: 0, pointsAfter: 3 })
  })
})

describe('rankTrend', () => {
  it('sens du mouvement', () => {
    expect(rankTrend(2, 1)).toBe('up')
    expect(rankTrend(1, 2)).toBe('down')
    expect(rankTrend(3, 3)).toBe('same')
    expect(rankTrend(null, 1)).toBe('same')
  })
})
