import { ref } from 'vue'
import api from '../services/api'
import { computeImpact, scopesFor } from '../utils/standingsImpact.js'

// Encart "impact au classement" d'une page de saisie : on photographie les classements touches
// juste avant l'enregistrement, puis juste apres, et on ne garde que les equipes des matchs
// valides. L'encart reste affiche jusqu'a la validation suivante (ou sa fermeture).
// Le calcul est accessoire : un echec de chargement d'un classement ne bloque jamais la saisie.
export function useStandingsImpact() {
  const impact = ref([])

  async function snapshot(scopes) {
    const entries = await Promise.all(
      scopes.map(async s => [s.key, await api.getStandings(s.competitionId, s.round ?? undefined)])
    )
    return new Map(entries)
  }

  // matches : matchs tels qu'ils seront enregistres (equipes eventuellement modifiees).
  // save    : enregistrement ; peut renvoyer le sous-ensemble de matchs reellement
  //           enregistres (echec en cours de lot), sinon tous sont consideres enregistres.
  async function track(matches, save) {
    const scopes = scopesFor(matches)
    let before = null
    if (scopes.length) {
      try {
        before = await snapshot(scopes)
      } catch (e) {
        console.warn('[impact] classement avant saisie indisponible, encart ignore', e?.message)
        before = null
      }
    }
    const saved = await save()
    const done = Array.isArray(saved) ? saved : matches
    if (!before || !done.length) {
      impact.value = []
      return saved
    }
    try {
      impact.value = computeImpact(done, before, await snapshot(scopesFor(done)))
    } catch (e) {
      console.warn('[impact] classement apres saisie indisponible, encart ignore', e?.message)
      impact.value = []
    }
    return saved
  }

  function dismissImpact() {
    impact.value = []
  }

  return { impact, track, dismissImpact }
}
