import { describe, expect, it } from 'vitest'
import { clubName, isClub } from './clubs.js'

describe('isClub', () => {
  it('ni selection nationale, ni place a determiner', () => {
    expect(isClub({ name: 'LENS', country: 'France' })).toBe(true)
    expect(isClub({ name: 'SHERIFF', country: null })).toBe(true)
    expect(isClub({ name: 'France', country: 'France' })).toBe(false)
    expect(isClub({ name: 'A DETERMINER (1)', country: null })).toBe(false)
  })
})

describe('clubName', () => {
  it('majuscules (accents compris), espaces reduits', () => {
    expect(clubName('  fc   Zürich ')).toBe('FC ZÜRICH')
  })
})
