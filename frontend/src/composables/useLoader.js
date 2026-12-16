import { ref } from 'vue'
import { apiErrorMessage } from '../utils/apiError'

/**
 * Etat d'un chargement de donnees : `loading` pendant l'appel, `error` (message a afficher) s'il
 * echoue, `loaded` des qu'un chargement a abouti. `run(task)` execute la tache et renvoie son
 * resultat, ou undefined en cas d'echec (l'erreur est deja tracee par l'intercepteur de l'API).
 * Deux appels qui se chevauchent : seul le dernier met a jour l'etat.
 */
export function useLoader(fallback) {
  const loading = ref(false)
  const error = ref('')
  const loaded = ref(false)
  let current = 0

  async function run(task) {
    const call = ++current
    loading.value = true
    error.value = ''
    try {
      const result = await task()
      if (call === current) loaded.value = true
      return result
    } catch (e) {
      if (call === current) error.value = apiErrorMessage(e, fallback)
      return undefined
    } finally {
      if (call === current) loading.value = false
    }
  }

  return { loading, error, loaded, run }
}
