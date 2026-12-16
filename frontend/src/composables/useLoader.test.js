import { describe, expect, it } from 'vitest'
import { useLoader } from './useLoader'

function deferred() {
  let resolve, reject
  const promise = new Promise((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

describe('useLoader', () => {
  it('passe par le chargement puis marque les données chargées', async () => {
    const { loading, loaded, error, run } = useLoader('Impossible de charger.')
    const call = deferred()
    const pending = run(() => call.promise)
    expect(loading.value).toBe(true)
    expect(loaded.value).toBe(false)

    call.resolve(42)
    expect(await pending).toBe(42)
    expect(loading.value).toBe(false)
    expect(loaded.value).toBe(true)
    expect(error.value).toBe('')
  })

  it('affiche un message d’erreur sans rejeter la promesse', async () => {
    const { loading, loaded, error, run } = useLoader('Impossible de charger les équipes.')
    const result = await run(() => Promise.reject({ isAxiosError: true, code: 'ERR_NETWORK' }))

    expect(result).toBeUndefined()
    expect(loading.value).toBe(false)
    expect(loaded.value).toBe(false)
    expect(error.value).toContain('Impossible de charger les équipes.')
    expect(error.value).toContain('Serveur injoignable')
  })

  it('efface l’erreur précédente au nouvel essai', async () => {
    const { error, loaded, run } = useLoader('Échec.')
    await run(() => Promise.reject(new Error('boom')))
    expect(error.value).toBe('Échec.')

    await run(() => Promise.resolve())
    expect(error.value).toBe('')
    expect(loaded.value).toBe(true)
  })

  it('ignore la fin d’un appel dépassé par un plus récent', async () => {
    const { loading, error, run } = useLoader('Échec.')
    const first = deferred()
    const second = deferred()
    const p1 = run(() => first.promise)
    const p2 = run(() => second.promise)

    second.resolve('ok')
    await p2
    first.reject(new Error('trop tard'))
    await p1

    expect(error.value).toBe('')
    expect(loading.value).toBe(false)
  })
})
