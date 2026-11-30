import { describe, expect, it } from 'vitest'
import { groupLogs, slotLabel } from './flashscore.js'

describe('flashscore', () => {
  it('journal groupe par type, erreurs en premier', () => {
    const groups = groupLogs([
      { kind: 'UPDATED', message: 'a' },
      { kind: 'PAGE_ERROR', message: 'b' },
      { kind: 'UPDATED', message: 'c' }
    ])
    expect(groups.map(g => g.kind)).toEqual(['PAGE_ERROR', 'UPDATED'])
    expect(groups[1].lines).toHaveLength(2)
  })

  it('creneau lisible', () => {
    expect(slotLabel(null, null, 'POSTPONED')).toBe('reporté')
    expect(slotLabel(null, null, 'SCHEDULED')).toBe('sans date')
    expect(slotLabel('2026-12-06', '21:00:00', 'SCHEDULED')).toMatch(/6 déc\.? 21:00$/)
  })
})
