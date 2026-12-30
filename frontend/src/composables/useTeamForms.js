import { ref } from 'vue'
import api from '../services/api'

// Forme (5 derniers matchs) des equipes affichees, par id d'equipe. Accessoire : un echec de
// chargement laisse simplement les pastilles absentes. Appels qui se chevauchent (changement de
// page) : seul le dernier compte.
export function useTeamForms() {
  const forms = ref({})
  let current = 0

  async function loadForms(teamIds) {
    const call = ++current
    const ids = [...new Set(teamIds)]
    let loaded = {}
    if (ids.length) {
      try {
        loaded = await api.getTeamForms(ids)
      } catch (e) {
        console.warn('[forme] chargement impossible, pastilles absentes', { teamIds: ids, message: e?.message })
      }
    }
    if (call === current) forms.value = loaded
  }

  function loadMatchForms(matches) {
    return loadForms(matches.flatMap(m => [m.team1Id, m.team2Id]))
  }

  return { forms, loadForms, loadMatchForms }
}
