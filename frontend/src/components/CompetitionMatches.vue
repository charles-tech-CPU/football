<template>
  <MatchCreationBar
    :competition-id="competitionId"
    :teams="teams"
    :competition-country="competitionCountry"
    @match-created="load"
    @team-created="reloadTeams"
  />

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <div v-if="anomalies" class="calendar-check">
    <strong>⚠️ Calendrier incohérent</strong>
    <ul>
      <li v-for="t in anomalies.wrongCounts" :key="`count-${t.teamId}`">
        {{ t.name }} : {{ t.count }} match{{ t.count > 1 ? 's' : '' }} au lieu de {{ anomalies.expected }}
      </li>
      <li v-for="d in anomalies.duplicates" :key="`dup-${d.homeName}-${d.awayName}`">
        {{ d.homeName }} reçoit {{ d.awayName }} {{ d.matches.length }} fois :
        <template v-for="(m, mi) in d.matches" :key="m.id">
          <span v-if="mi"> · </span>
          <button v-if="isDecided(m)" type="button" class="link-btn" @click="roundFilter = m.roundLabel">
            {{ m.roundLabel }}{{ m.date ? ` (${m.date})` : '' }}
          </button>
          <span v-else>{{ m.roundLabel }} (à venir)</span>
        </template>
      </li>
      <li v-for="p in anomalies.missing" :key="`miss-${p.homeName}-${p.awayName}`">
        Manquant : {{ p.homeKnown ? `${p.homeName} reçoit ${p.awayName}` : `${p.homeName} – ${p.awayName}` }}
      </li>
    </ul>
    <p class="section-intro">
      Un résultat saisi sur le mauvais match crée un doublon et un manque (et une « 2e phase » fantôme
      dans les résultats) : ouvre la journée du doublon, remplace ses équipes par celles du match
      manquant et corrige le score, ou supprime le match en trop.
    </p>
  </div>

  <div v-if="rounds.length > 1" class="filters">
    <select v-model="roundFilter" aria-label="Filtrer par tour">
      <option value="">Toutes les journées / tous les tours</option>
      <option v-for="r in rounds" :key="r" :value="r">{{ r }}</option>
    </select>
  </div>

  <div v-if="!roundFilter && pageCount > 1" class="round-pager">
    <button type="button" :disabled="page >= pageCount - 1" @click="page++">← Journées précédentes</button>
    <span class="round-pager-label">{{ pageRounds.toReversed().join(' · ') }}</span>
    <button type="button" :disabled="page === 0" @click="page--">Journées suivantes →</button>
  </div>

  <table v-if="filteredMatches.length">
    <thead>
      <tr>
        <th>Round</th>
        <th>Date</th>
        <th>Heure</th>
        <th>Équipe 1</th>
        <th></th>
        <th></th>
        <th>Équipe 2</th>
        <th>Pronostic</th>
        <th>Statut</th>
        <th></th>
      </tr>
    </thead>
    <tbody>
      <tr
        v-for="m in filteredMatches"
        :key="m.id"
        :class="{ 'row-scheduled': m.status === 'SCHEDULED', 'row-draw': isDraw(m), ...statusRowClass(m.status) }"
      >
        <td>{{ m.roundLabel }}</td>
        <td>{{ m.date ?? '—' }}</td>
        <td>{{ formatTime(m.time) }}</td>
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team1Name" :logo-path="m.team1LogoPath" />
            <TeamSelect v-model="edits[m.id].team1Id" :teams="sortedTeams" aria-label="Équipe domicile" />
          </span>
        </td>
        <td>
          <input v-model.number="edits[m.id].score1" aria-label="Buts équipe domicile" class="score-input" type="number" min="0" />
        </td>
        <td>
          <input v-model.number="edits[m.id].score2" aria-label="Buts équipe extérieur" class="score-input" type="number" min="0" />
        </td>
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team2Name" :logo-path="m.team2LogoPath" />
            <TeamSelect v-model="edits[m.id].team2Id" :teams="sortedTeams" aria-label="Équipe extérieur" />
          </span>
        </td>
        <td><PredictionBadge :prediction="predictions[m.id]" :team1-name="m.team1Name" :team2-name="m.team2Name" /></td>
        <td>{{ statusLabel(m.status) }}</td>
        <td>
          <button @click="saveScore(m)">Enregistrer</button>
          <SwapHomeButton :match="m" @swapped="applySwapped" />
          <button type="button" class="delete-btn" title="Supprimer ce match" aria-label="Supprimer ce match" @click="deleteMatch(m)">🗑</button>
        </td>
      </tr>
    </tbody>
  </table>
  <p v-else-if="loaded && !loadError" class="empty-state">Aucun match pour ce filtre.</p>

  <p v-if="error" class="error-text">{{ error }}</p>
  <StandingsImpact :impact="impact" @close="dismissImpact" />
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import TeamLogo from './TeamLogo.vue'
import LoadStatus from './LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import MatchCreationBar from './MatchCreationBar.vue'
import { deleteConfirmMessage, isDecided, teamChangeLines } from '../utils/matchEdit'
import { formatTime } from '../utils/format'
import { roundsByRecency } from '../utils/rounds'
import { calendarAnomalies } from '../utils/calendarCheck'
import TeamSelect from './TeamSelect.vue'
import SwapHomeButton from './SwapHomeButton.vue'
import StandingsImpact from './StandingsImpact.vue'
import PredictionBadge from './PredictionBadge.vue'
import { usePredictions } from '../composables/usePredictions.js'
import { useStandingsImpact } from '../composables/useStandingsImpact.js'

const props = defineProps({
  competitionId: { type: [String, Number], required: true },
  // Fragments (insensibles a la casse) : un match n'est garde que si son round_label
  // contient au moins un de ces fragments. Pas de filtre => tous les matchs.
  roundIncludes: { type: Array, default: null },
  // Championnat a format fixe (pas de 2e phase) : signale doublons et matchs manquants.
  checkCalendar: { type: Boolean, default: false }
})

const matches = ref([])
const teams = ref([])
const { loading, error: loadError, loaded, run: runLoad } = useLoader('Impossible de charger les matchs de la compétition.')
const error = ref('')
// Pronostics maison (championnat) : verdict ✓ / ✗ une fois le match joue.
const { predictions, loadPredictions } = usePredictions()
// Encart "impact au classement" apres chaque score valide.
const { impact, track, dismissImpact } = useStandingsImpact()
const edits = reactive({})
const roundFilter = ref('')
const competitionCountry = ref(null)
const totalRounds = ref(null)

const scopedMatches = computed(() => {
  if (!props.roundIncludes) return matches.value
  const fragments = props.roundIncludes.map(f => f.toUpperCase())
  return matches.value.filter(m => fragments.some(f => (m.roundLabel ?? '').toUpperCase().includes(f)))
})

const playedMatches = computed(() => {
  const played = scopedMatches.value.filter(isDecided)
  return played.slice().sort((a, b) => {
    const ad = a.date ?? '', bd = b.date ?? ''
    if (ad !== bd) return bd.localeCompare(ad)
    return (b.time ?? '').localeCompare(a.time ?? '')
  })
})
const rounds = computed(() => roundsByRecency(playedMatches.value))

const anomalies = computed(() => (props.checkCalendar && loaded.value ? calendarAnomalies(matches.value, totalRounds.value) : null))

// Sans filtre, les journees sont paginees par ROUNDS_PER_PAGE, les plus recentes d'abord
// (page 0 = derniere et avant-derniere journee jouees).
const ROUNDS_PER_PAGE = 2
const page = ref(0)
const pageCount = computed(() => Math.ceil(rounds.value.length / ROUNDS_PER_PAGE))
const pageRounds = computed(() => rounds.value.slice(page.value * ROUNDS_PER_PAGE, (page.value + 1) * ROUNDS_PER_PAGE))

const filteredMatches = computed(() => {
  if (roundFilter.value) return playedMatches.value.filter(m => m.roundLabel === roundFilter.value)
  return pageRounds.value.flatMap(r => playedMatches.value.filter(m => m.roundLabel === r))
})

function isDraw(m) {
  return isDecided(m) && m.score1 === m.score2
}

const STATUS_LABELS = {
  SCHEDULED: 'À venir',
  COMPLETED: 'Joué',
  POSTPONED: 'Reporté',
  SUSPENDED: 'Suspendu',
  FORFEIT: 'Forfait'
}

function statusLabel(status) {
  return STATUS_LABELS[status] ?? status
}

function statusRowClass(status) {
  if (status === 'POSTPONED') return { 'row-postponed': true }
  if (status === 'SUSPENDED') return { 'row-suspended': true }
  if (status === 'FORFEIT') return { 'row-forfeit': true }
  return {}
}

// Matchs inverses (cf. SwapHomeButton) : mis a jour sur place pour garder filtre et page.
function applySwapped(swapped) {
  for (const s of swapped) {
    const i = matches.value.findIndex(m => m.id === s.id)
    if (i !== -1) matches.value[i] = { ...matches.value[i], ...s }
    edits[s.id] = { team1Id: s.team1Id, team2Id: s.team2Id, score1: s.score1, score2: s.score2 }
  }
  void loadPredictions(matches.value)
}

function load() {
  return runLoad(fetchMatches)
}

async function fetchMatches() {
  roundFilter.value = ''
  page.value = 0
  const competitionId = Number(props.competitionId)
  const [matchList, teamList, competitions] = await Promise.all([
    api.getMatchesByCompetition(competitionId),
    api.getTeams({ competitionId }),
    api.getCompetitions()
  ])
  matches.value = matchList
  teams.value = teamList
  void loadPredictions(matchList)
  const competition = competitions.find(c => c.id === competitionId)
  competitionCountry.value = competition?.country ?? null
  totalRounds.value = competition?.totalRounds ?? null

  for (const key of Object.keys(edits)) delete edits[key]
  for (const m of matchList) {
    edits[m.id] = { team1Id: m.team1Id, team2Id: m.team2Id, score1: m.score1, score2: m.score2 }
  }
}

// Un club vient d'etre cree : on recharge la liste proposee dans les formulaires.
async function reloadTeams() {
  try {
    teams.value = await api.getTeams({ competitionId: Number(props.competitionId) })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Impossible de recharger la liste des clubs.')
  }
}

const sortedTeams = computed(() => teams.value.slice().sort((a, b) => a.name.localeCompare(b.name)))

function teamNameById(id) {
  return teams.value.find(t => t.id === id)?.name ?? '?'
}

function confirmTeamChangeIfNeeded(match, edit) {
  const lines = teamChangeLines(match, edit, teamNameById)
  return lines.length === 0 || window.confirm(`Confirmer la modification du match ?\n${lines.join('\n')}`)
}

async function saveScore(match) {
  error.value = ''
  const edit = edits[match.id]
  if (!confirmTeamChangeIfNeeded(match, edit)) {
    edit.team1Id = match.team1Id
    edit.team2Id = match.team2Id
    return
  }
  try {
    const saved = { ...match, team1Id: edit.team1Id, team2Id: edit.team2Id }
    await track([saved], () => api.updateMatch(match.id, {
      competitionId: match.competitionId,
      roundLabel: match.roundLabel,
      date: match.date,
      time: match.time,
      team1Id: edit.team1Id,
      team2Id: edit.team2Id,
      score1: edit.score1,
      score2: edit.score2
    }))
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, "Erreur lors de l'enregistrement du score.")
  }
}

async function deleteMatch(match) {
  error.value = ''
  if (!window.confirm(deleteConfirmMessage(match))) return
  try {
    await api.deleteMatch(match.id)
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Erreur lors de la suppression du match.')
  }
}

watch(() => props.competitionId, load)
onMounted(load)
</script>

<style scoped>
.calendar-check {
  margin: 12px 0;
  padding: 12px 16px;
  border: 1px solid var(--danger);
  border-radius: 10px;
  background: var(--surface);
}
.calendar-check ul {
  margin: 8px 0;
  padding-left: 20px;
}
.link-btn {
  padding: 0;
  border: none;
  background: none;
  color: var(--accent);
  text-decoration: underline;
  cursor: pointer;
}
.round-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 12px 0;
}
.round-pager-label {
  font-weight: 700;
}
</style>
