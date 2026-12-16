import { describe, expect, it } from 'vitest'
import { apiErrorMessage, describeFailedCall } from './apiError'

const FALLBACK = 'Impossible de charger les équipes.'

describe('apiErrorMessage', () => {
  it('reprend le message du backend quand il y en a un', () => {
    const e = { isAxiosError: true, response: { status: 404, data: { error: 'Equipe introuvable : 9' } } }
    expect(apiErrorMessage(e, FALLBACK)).toBe('Equipe introuvable : 9')
  })

  it('explique un délai dépassé, avec la durée configurée', () => {
    const e = { isAxiosError: true, code: 'ECONNABORTED', config: { timeout: 20000 } }
    expect(apiErrorMessage(e, FALLBACK)).toBe(
      `${FALLBACK} Le serveur n'a pas répondu en 20 s : réessaie dans un instant.`
    )
  })

  it('explique un serveur injoignable (pas de réponse)', () => {
    const e = { isAxiosError: true, code: 'ERR_NETWORK', message: 'Network Error' }
    expect(apiErrorMessage(e, FALLBACK)).toContain('Serveur injoignable')
  })

  it('donne le statut d’une erreur serveur sans message', () => {
    const e = { isAxiosError: true, response: { status: 503, data: '' } }
    expect(apiErrorMessage(e, FALLBACK)).toBe(`${FALLBACK} (erreur serveur 503)`)
  })

  it('donne le statut HTTP d’une autre erreur sans message', () => {
    const e = { isAxiosError: true, response: { status: 405, data: {} } }
    expect(apiErrorMessage(e, FALLBACK)).toBe(`${FALLBACK} (HTTP 405)`)
  })

  it('se rabat sur le message par défaut pour une erreur qui ne vient pas de l’API', () => {
    expect(apiErrorMessage(new TypeError('x is undefined'), FALLBACK)).toBe(FALLBACK)
    expect(apiErrorMessage(undefined)).toBe('Erreur inattendue.')
  })
})

describe('describeFailedCall', () => {
  it('résume l’appel en échec pour la console', () => {
    const e = {
      config: { method: 'get', baseURL: 'http://h:8081/api', url: '/teams', params: { competitionId: 3 } },
      response: { status: 404, data: { error: 'Competition introuvable : 3' } }
    }
    expect(describeFailedCall(e)).toEqual({
      method: 'GET',
      url: 'http://h:8081/api/teams',
      params: { competitionId: 3 },
      status: 404,
      message: 'Competition introuvable : 3'
    })
  })

  it('distingue délai dépassé et coupure réseau', () => {
    expect(describeFailedCall({ code: 'ECONNABORTED', message: 'timeout' }).status).toBe('timeout')
    expect(describeFailedCall({ code: 'ERR_NETWORK', message: 'Network Error' }).status).toBe('network')
  })
})
