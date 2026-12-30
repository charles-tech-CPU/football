<template>
  <p class="section-intro">
    Matchs pas encore joués (à venir, reportés ou suspendus). Un forfait compte comme une victoire 3-0 de
    l'adversaire (qualification d'office en coupe) et quitte la liste une fois enregistré.
  </p>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <div v-if="upcoming.length" class="table-scroll">
  <table>
    <thead>
      <tr>
        <th>Round</th>
        <th>Date</th>
        <th>Heure</th>
        <th>Équipe 1</th>
        <th></th>
        <th></th>
        <th>Équipe 2</th>
        <th title="5 derniers matchs de chaque équipe, toutes compétitions confondues (le plus récent à droite)">Forme</th>
        <th>Pronostic</th>
        <th>Statut</th>
        <th></th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="m in upcoming" :key="m.id" :class="rowClass(m)">
        <td>{{ m.roundLabel }}</td>
        <MatchDateTimeCells v-model:date="edits[m.id].date" v-model:time="edits[m.id].time" />
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team1Name" :logo-path="m.team1LogoPath" />
            <TeamSelect v-model="edits[m.id].team1Id" :teams="sortedTeams" aria-label="Équipe domicile" />
          </span>
        </td>
        <MatchScoreCells v-model:score1="edits[m.id].score1" v-model:score2="edits[m.id].score2" />
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team2Name" :logo-path="m.team2LogoPath" />
            <TeamSelect v-model="edits[m.id].team2Id" :teams="sortedTeams" aria-label="Équipe extérieur" />
          </span>
        </td>
        <td><MatchForms :match="m" :forms="forms" /></td>
        <td><PredictionBadge :prediction="predictions[m.id]" :team1-name="m.team1Name" :team2-name="m.team2Name" /></td>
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
          <SwapHomeButton :match="m" @swapped="load" />
          <button type="button" class="delete-btn" title="Supprimer ce match" aria-label="Supprimer ce match" @click="deleteMatch(m)">🗑</button>
        </td>
      </tr>
    </tbody>
  </table>
  </div>
  <div v-if="dirtyMatches.length" class="bulk-save">
    <button type="button" :disabled="saving" @click="saveAll">Enregistrer tout ({{ dirtyMatches.length }})</button>
    <span class="bulk-save-hint">Entrée dans une case de score passe à la suivante.</span>
  </div>
  <p v-else-if="loaded && !loadError && !upcoming.length" class="empty-state">Tous les matchs de cette compétition ont été joués.</p>
  <p v-if="error" class="error-text">{{ error }}</p>
  <StandingsImpact :impact="impact" @close="dismissImpact" />
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import api from '../services/api'
import TeamLogo from './TeamLogo.vue'
import LoadStatus from './LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import MatchDateTimeCells from './MatchDateTimeCells.vue'
import MatchScoreCells from './MatchScoreCells.vue'
import MatchStatusSelect from './MatchStatusSelect.vue'
import { useMatchEdits } from '../composables/useMatchEdits'
import TeamSelect from './TeamSelect.vue'
import StandingsImpact from './StandingsImpact.vue'
import MatchForms from './MatchForms.vue'
import PredictionBadge from './PredictionBadge.vue'
import { usePredictions } from '../composables/usePredictions.js'
import { useTeamForms } from '../composables/useTeamForms.js'
import SwapHomeButton from './SwapHomeButton.vue'
import { isDecided } from '../utils/matchEdit.js'

const props = defineProps({
  competitionId: { type: [String, Number], required: true },
  // Fragments (insensibles a la casse) : un match n'est garde que si son round_label
  // contient au moins un de ces fragments.
  roundIncludes: { type: Array, default: null },
  // Fragments (insensibles a la casse) : un match est ecarte si son round_label
  // contient l'un de ces fragments (applique apres roundIncludes).
  roundExcludes: { type: Array, default: null }
})

const matches = ref([])
const teams = ref([])
const { loading, error: loadError, loaded, run: runLoad } = useLoader('Impossible de charger les matchs à venir.')

const sortedTeams = computed(() => teams.value.slice().sort((a, b) => a.name.localeCompare(b.name)))

const upcoming = computed(() => {
  let list = matches.value.filter(m => !isDecided(m))
  if (props.roundIncludes) {
    const fragments = props.roundIncludes.map(f => f.toUpperCase())
    list = list.filter(m => fragments.some(f => (m.roundLabel ?? '').toUpperCase().includes(f)))
  }
  if (props.roundExcludes) {
    const fragments = props.roundExcludes.map(f => f.toUpperCase())
    list = list.filter(m => !fragments.some(f => (m.roundLabel ?? '').toUpperCase().includes(f)))
  }
  return list
})

// Pronostics maison (championnat uniquement).
const { predictions, loadPredictions } = usePredictions()
// Forme des deux equipes, a cote du pronostic.
const { forms, loadMatchForms } = useTeamForms()

const { edits, error, saving, resetEdits, dirtyMatches, rowClass, saveMatch, saveAll, deleteMatch, impact, dismissImpact } = useMatchEdits({
  teams,
  reload: load
})

function load() {
  const competitionId = Number(props.competitionId)
  return runLoad(async () => {
    const [matchList, teamList] = await Promise.all([
      api.getMatchesByCompetition(competitionId),
      api.getTeams({ competitionId })
    ])
    matches.value = matchList
    teams.value = teamList
    resetEdits(matches.value)
    void loadPredictions(matches.value)
    void loadMatchForms(upcoming.value)
  })
}

watch(() => props.competitionId, load)
onMounted(load)
</script>
