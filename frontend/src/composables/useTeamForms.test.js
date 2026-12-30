import { beforeEach, describe, expect, it, vi } from 'vitest'
import api from '../services/api'
import { useTeamForms } from './useTeamForms.js'

vi.mock('../services/api', () => ({ default: { getTeamForms: vi.fn() } }))

describe('useTeamForms', () => {
  beforeEach(() => { vi.mocked(api.getTeamForms).mockReset() })

  it('demande chaque équipe des matchs une seule fois', async () => {
    vi.mocked(api.getTeamForms).mockResolvedValue({ 1: [], 2: [], 3: [] })
    const { forms, loadMatchForms } = useTeamForms()
    await loadMatchForms([{ team1Id: 1, team2Id: 2 }, { team1Id: 3, team2Id: 1 }])
    expect(api.getTeamForms).toHaveBeenCalledExactlyOnceWith([1, 2, 3])
    expect(forms.value).toEqual({ 1: [], 2: [], 3: [] })
  })

  it('sans équipe, aucun appel', async () => {
    const { forms, loadForms } = useTeamForms()
    await loadForms([])
    expect(api.getTeamForms).not.toHaveBeenCalled()
    expect(forms.value).toEqual({})
  })

  it('un échec laisse les pastilles absentes sans rejeter', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    vi.mocked(api.getTeamForms).mockRejectedValue(new Error('coupure'))
    const { forms, loadForms } = useTeamForms()
    await loadForms([1])
    expect(forms.value).toEqual({})
    expect(warn).toHaveBeenCalledOnce()
    warn.mockRestore()
  })

  it('ignore la réponse d’un appel dépassé', async () => {
    let resolveFirst
    vi.mocked(api.getTeamForms)
      .mockReturnValueOnce(new Promise(resolve => { resolveFirst = resolve }))
      .mockResolvedValueOnce({ 2: [] })
    const { forms, loadForms } = useTeamForms()
    const first = loadForms([1])
    await loadForms([2])
    resolveFirst({ 1: [] })
    await first
    expect(forms.value).toEqual({ 2: [] })
  })
})
