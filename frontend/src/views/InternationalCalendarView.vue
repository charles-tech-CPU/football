<template>
  <section class="hero">
    <span class="hero-eyebrow">Sélections nationales</span>
    <h1>Calendrier international</h1>
    <p class="section-intro">
      Sélections nationales, saison 2026-2027, toutes confédérations. Équipes fixes (pas de
      correction possible ici) ; date, heure, score et statut restent modifiables au fil des rencontres.
      Un match dont le score est saisi quitte le calendrier : il apparaît dans l'onglet « Résultats »
      des classements internationaux.
    </p>
  </section>

  <InternationalNav />

  <div class="filters">
    <select v-model="confederationFilter" aria-label="Filtrer par confédération">
      <option value="all">Toutes les confédérations</option>
      <option v-for="c in CONFEDERATIONS" :key="c.code" :value="c.code">{{ c.label }}</option>
    </select>
    <InternationalMatchCreation :matches="allMatches" @match-created="reloadKeepingOrder" />
    <span v-if="filteredMatches.length" class="page-info">{{ filteredMatches.length }} match{{ filteredMatches.length > 1 ? 's' : '' }}</span>
  </div>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <div v-if="filteredMatches.length" class="table-scroll">
    <table>
      <thead>
        <tr>
          <th>Date</th>
          <th>Heure</th>
          <th>Compétition</th>
          <th>Groupe / Journée</th>
          <th>Équipe 1</th>
          <th></th>
          <th></th>
          <th>Équipe 2</th>
          <th title="5 derniers matchs de chaque équipe, toutes compétitions confondues (le plus récent à droite)">Forme</th>
          <th>Statut</th>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="m in filteredMatches" :key="m.id" :class="rowClass(m)">
          <MatchDateTimeCells v-model:date="edits[m.id].date" v-model:time="edits[m.id].time" flag-missing-time />
          <td>
            <span class="team-cell" :class="confederationBadgeClass(m)">{{ m.competitionName }}</span>
          </td>
          <td>{{ m.roundLabel }}</td>
          <td>
            <span class="team-cell">
              <FlagIcon :country="m.team1Country" />
              {{ m.team1Name }}
            </span>
          </td>
          <MatchScoreCells v-model:score1="edits[m.id].score1" v-model:score2="edits[m.id].score2" />
          <td>
            <span class="team-cell">
              <FlagIcon :country="m.team2Country" />
              {{ m.team2Name }}
            </span>
          </td>
          <td><MatchForms :match="m" :forms="forms" /></td>
          <td>
            <MatchStatusSelect
              v-model="edits[m.id].status"
              v-model:score1="edits[m.id].score1"
              v-model:score2="edits[m.id].score2"
              :team1-name="m.team1Name"
              :team2-name="m.team2Name"
/>
          </td>
          <td>
            <button @click="saveMatch(m)">Enregistrer</button>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
  <p v-else-if="loaded && !loadError" class="empty-state">
    Aucun match programmé pour cette confédération pour la saison 2026-2027{{ confederationFilter !== 'all' ? " ('" + confederationLabel + "')" : '' }}.
  </p>

  <ul v-if="matches.length" class="standings-legend">
    <li v-for="c in CONFEDERATIONS" :key="c.code"><span class="legend-swatch" :class="c.legendClass"></span>{{ c.label }}</li>
  </ul>

  <p v-if="error" class="error-text">{{ error }}</p>
  <StandingsImpact :impact="impact" @close="dismissImpact" />
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import InternationalMatchCreation from '../components/InternationalMatchCreation.vue'
import InternationalNav from '../components/InternationalNav.vue'
import MatchForms from '../components/MatchForms.vue'
import MatchDateTimeCells from '../components/MatchDateTimeCells.vue'
import MatchScoreCells from '../components/MatchScoreCells.vue'
import MatchStatusSelect from '../components/MatchStatusSelect.vue'
import StandingsImpact from '../components/StandingsImpact.vue'
import { useMatchEdits } from '../composables/useMatchEdits'
import { useTeamForms } from '../composables/useTeamForms.js'
import { isPlayed } from '../utils/matchEdit.js'
import { CONFEDERATIONS, confederationForCompetitionCode, confederationBadgeClass } from '../utils/confederations'

const matches = ref([])
// Tous les matchs de la saison (joues compris) : competitions et selections du formulaire d'ajout.
const allMatches = ref([])
const { loading, error: loadError, loaded, run } = useLoader('Impossible de charger le calendrier international.')
const confederationFilter = ref('all')

const confederationLabel = computed(() => CONFEDERATIONS.find(c => c.code === confederationFilter.value)?.label ?? '')

const filteredMatches = computed(() => {
  if (confederationFilter.value === 'all') return matches.value
  return matches.value.filter(m => confederationForCompetitionCode(m.competitionCode)?.code === confederationFilter.value)
})

// Equipes non modifiables ici (selections nationales) : pas de liste de clubs a proposer.
const { edits, error, resetEdits, rowClass, saveMatch, impact, dismissImpact } = useMatchEdits({ reload: reloadKeepingOrder })

const { forms, loadMatchForms } = useTeamForms()

// Matchs joues : dans l'onglet Resultats des classements internationaux, plus ici.
async function fetchUpcoming() {
  allMatches.value = await api.getInternationalMatches()
  const upcoming = allMatches.value.filter(m => !isPlayed(m))
  void loadMatchForms(upcoming)
  return upcoming
}

function load() {
  return run(async () => {
    matches.value = await fetchUpcoming()
    resetEdits(matches.value)
  })
}

// Apres un enregistrement : on garde l'ordre affiche (sinon un match dont on change
// l'heure "saute" ailleurs dans la liste, retriee par date/heure) ; seul un match dont
// le score vient d'etre saisi disparait.
function reloadKeepingOrder() {
  const position = new Map(matches.value.map((m, i) => [m.id, i]))
  return run(async () => {
    const fresh = await fetchUpcoming()
    matches.value = fresh.toSorted((a, b) => (position.get(a.id) ?? Infinity) - (position.get(b.id) ?? Infinity))
    resetEdits(matches.value)
  })
}

onMounted(load)
</script>

<style scoped>
.page-info {
  color: var(--text-muted);
  font-size: 0.9em;
}
</style>
