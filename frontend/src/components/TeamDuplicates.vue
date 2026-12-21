<template>
  <p class="section-intro">
    Clubs d'un même pays aux noms très proches, qui ne se sont jamais affrontés. Pour un vrai doublon, choisis le nom à
    conserver puis fusionne : les matchs, statuts et palmarès de l'autre club lui sont réaffectés, et l'autre est supprimé.
  </p>
  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />
  <p v-if="success" role="status">{{ success }}</p>

  <ul v-if="pairs.length" class="duplicates">
    <li v-for="p in pairs" :key="pairKey(p)" class="duplicate">
      <fieldset :disabled="busy">
        <legend>
          Ressemblance {{ p.similarity }} %
          <span v-if="p.team1.country ?? p.team2.country">· {{ canonicalCountry(p.team1.country ?? p.team2.country) }}</span>
        </legend>
        <label v-for="side in sides(p)" :key="side.team.id" class="duplicate-side">
          <input v-model="kept[pairKey(p)]" type="radio" :name="pairKey(p)" :value="side.team.id" />
          <TeamLogo :name="side.team.name" :country="side.team.country" :logo-path="side.team.logoPath" />
          <strong>{{ side.team.name }}</strong>
          <span class="duplicate-matches">{{ side.matches }} match{{ side.matches > 1 ? 's' : '' }}</span>
          <router-link :to="`/equipes/${side.team.id}`" :aria-label="`Fiche de ${side.team.name}`">Fiche</router-link>
        </label>
        <button type="button" :disabled="!kept[pairKey(p)]" @click="merge(p)">
          {{ kept[pairKey(p)] ? `Fusionner dans ${choice(p).target.team.name}` : 'Fusionner (choisis le nom à conserver)' }}
        </button>
        <p v-if="errors[pairKey(p)]" class="error-text">{{ errors[pairKey(p)] }}</p>
      </fieldset>
    </li>
  </ul>
  <p v-else-if="loaded && !loadError" class="empty-state">Aucun doublon probable.</p>
</template>

<script setup>
// Doublons probables (cf. TeamDuplicateService) : jamais de fusion sans choix du nom puis confirmation.
import { onMounted, reactive, ref } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import LoadStatus from './LoadStatus.vue'
import TeamLogo from './TeamLogo.vue'
import { useLoader } from '../composables/useLoader'
import { canonicalCountry } from '../utils/countryFlags'

const emit = defineEmits(['merged'])

const { loading, error: loadError, loaded, run } = useLoader('Impossible de chercher les doublons.')
const pairs = ref([])
// Par paire : id du club conserve, et erreur de la derniere fusion tentee.
const kept = reactive({})
const errors = reactive({})
const busy = ref(false)
const success = ref('')

function pairKey(p) {
  return `${p.team1.id}-${p.team2.id}`
}

function sides(p) {
  return [{ team: p.team1, matches: p.matches1 }, { team: p.team2, matches: p.matches2 }]
}

function choice(p) {
  const [first, second] = sides(p)
  return kept[pairKey(p)] === first.team.id ? { target: first, source: second } : { target: second, source: first }
}

function load() {
  return run(async () => {
    pairs.value = await api.getDuplicateTeams()
  })
}

async function merge(p) {
  const { target, source } = choice(p)
  const question = `Fusionner « ${source.team.name} » dans « ${target.team.name} » ?\n`
    + `${source.matches} match(s) réaffecté(s) à ${target.team.name}, puis ${source.team.name} est supprimé. Cette action est définitive.`
  if (!window.confirm(question)) return
  const key = pairKey(p)
  busy.value = true
  success.value = ''
  errors[key] = ''
  try {
    await api.mergeTeam(source.team.id, target.team.id)
    success.value = `"${source.team.name}" a été fusionné dans "${target.team.name}".`
    emit('merged')
    await load()
  } catch (e) {
    errors[key] = apiErrorMessage(e, 'Erreur lors de la fusion.')
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.duplicates {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 340px), 1fr));
  gap: 12px;
  margin: 0 0 24px;
  padding: 0;
  list-style: none;
}
.duplicate fieldset {
  height: 100%;
  box-sizing: border-box;
  margin: 0;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.duplicate legend {
  color: var(--text-muted);
  font-size: 14px;
}
.duplicate-side {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  cursor: pointer;
}
.duplicate-matches {
  margin-left: auto;
  color: var(--text-muted);
  font-size: 14px;
}
.duplicate button {
  margin-top: 8px;
}
.duplicate button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
