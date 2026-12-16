import { ref } from 'vue'
import api from '../services/api'
import { leagueIdsOf } from '../utils/predictions.js'

// Pronostics des matchs de championnat affiches, par id de match. Accessoire : un echec de
// chargement laisse simplement la colonne vide.
export function usePredictions() {
  const predictions = ref({})

  async function loadPredictions(matches) {
    const ids = leagueIdsOf(matches)
    if (!ids.length) {
      predictions.value = {}
      return
    }
    try {
      const list = await api.getPredictions(ids)
      predictions.value = Object.fromEntries(list.map(p => [p.matchId, p]))
    } catch (e) {
      console.warn('[pronostics] chargement impossible, colonne laissee vide', { matchIds: ids, message: e?.message })
      predictions.value = {}
    }
  }

  return { predictions, loadPredictions }
}
