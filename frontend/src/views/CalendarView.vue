<template>
  <section class="hero">
    <span class="hero-eyebrow">Clubs</span>
    <h1>Calendrier</h1>
    <p class="section-intro">Matchs pas encore joués (hors reportés/suspendus), du plus proche au plus lointain. Filtrable par type de compétition, 20 par page. 🔥 = affiche à voir de la journée, selon le classement ; 🆘 = match de relégation (5 dernières journées, deux équipes en zone rouge ou à 3 points maximum) ; ⚔️ = derby ou rivalité.</p>
  </section>

  <div class="filters">
    <select v-model="typeFilter" aria-label="Filtrer par type de compétition" @change="onFilterChange">
      <option value="league">Championnats</option>
      <option value="cup">Coupes nationales</option>
      <option value="ldc">Ligue des Champions</option>
      <option value="el">Europa League</option>
      <option value="ec">Conference League</option>
      <option value="all">Toutes les compétitions</option>
    </select>
    <span v-if="totalCount" class="page-info">{{ totalCount }} match{{ totalCount > 1 ? 's' : '' }}</span>
    <router-link to="/reportes-suspendus" class="action-btn action-btn--secondary">Reportés / Suspendus</router-link>
    <router-link to="/flashscore" class="action-btn action-btn--secondary">
      Mises à jour FlashScore<span v-if="flashscorePending" class="pending-badge">{{ flashscorePending }}</span>
    </router-link>
  </div>

  <RivalryManager :teams="teams" @changed="onRivalriesChanged" />

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <div v-if="matches.length" class="table-scroll">
  <table>
    <thead>
      <tr>
        <th>Date</th>
        <th>Heure</th>
        <th>Compétition</th>
        <th>Journée</th>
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
      <template v-for="m in matches" :key="m.id">
      <tr :class="rowClass(m)">
        <MatchDateTimeCells v-model:date="edits[m.id].date" v-model:time="edits[m.id].time" flag-missing-time />
        <td>
          <router-link :to="competitionLink(m)" class="team-cell competition-link" :class="competitionBadgeClass(m)" title="Voir le classement">
            <FlagIcon v-if="m.competitionCountry" :country="m.competitionCountry" />
            {{ m.competitionName }}
          </router-link>
        </td>
        <td>
          {{ m.roundLabel }}
          <span v-if="m.featured" class="featured-match" title="Affiche de la journée : à voir" aria-label="Affiche de la journée">🔥</span>
          <span v-if="m.relegationBattle" class="featured-match" title="Match de relégation : les deux équipes luttent pour le maintien" aria-label="Match de relégation">🆘</span>
          <span v-if="m.rivalry" class="featured-match" :title="m.rivalry" :aria-label="m.rivalry">⚔️</span>
        </td>
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team1Name" :country="m.team1Country" :logo-path="m.team1LogoPath" />
            <FlagIcon v-if="isContinental(m)" :country="m.team1Country" />
            <span v-if="m.team1LeagueRank" class="league-rank" :title="leagueRankTitle(m, m.team1LeagueRank)">{{ formatRank(m.team1LeagueRank) }}</span>
            <TeamSelect v-model="edits[m.id].team1Id" :teams="teamOptionsFor(m, edits[m.id].team1Id)" aria-label="Équipe domicile" />
          </span>
        </td>
        <MatchScoreCells v-model:score1="edits[m.id].score1" v-model:score2="edits[m.id].score2" />
        <td>
          <span class="team-cell">
            <TeamLogo :name="m.team2Name" :country="m.team2Country" :logo-path="m.team2LogoPath" />
            <FlagIcon v-if="isContinental(m)" :country="m.team2Country" />
            <span v-if="m.team2LeagueRank" class="league-rank" :title="leagueRankTitle(m, m.team2LeagueRank)">{{ formatRank(m.team2LeagueRank) }}</span>
            <TeamSelect v-model="edits[m.id].team2Id" :teams="teamOptionsFor(m, edits[m.id].team2Id)" aria-label="Équipe extérieur" />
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
      <tr v-if="penaltiesNeeded(m, edits[m.id])" :class="['penalty-row', rowClass(m)]">
        <td colspan="4" class="penalty-label">
          Tirs au but<span v-if="hasOtherLegs(m)"> (cumul {{ aggregateLabel(m) }})</span>
        </td>
        <MatchScoreCells v-model:score1="edits[m.id].penaltyScore1" v-model:score2="edits[m.id].penaltyScore2" />
        <td colspan="5"></td>
      </tr>
      </template>
    </tbody>
  </table>
  </div>
  <div v-if="dirtyMatches.length" class="bulk-save">
    <button type="button" :disabled="saving" @click="saveAll">Enregistrer tout ({{ dirtyMatches.length }})</button>
    <span class="bulk-save-hint">Entrée dans une case de score passe à la suivante.</span>
  </div>
  <p v-else-if="loaded && !loadError && !matches.length" class="empty-state">Aucun match pour ce filtre.</p>

  <div v-if="totalPages > 1" class="pagination">
    <button type="button" :disabled="loading || currentPage === 0" @click="prevPage">← Précédent</button>
    <span>Page {{ currentPage + 1 }} / {{ totalPages }}</span>
    <button type="button" :disabled="loading || currentPage >= totalPages - 1" @click="nextPage">Suivant →</button>
  </div>

  <p v-if="error" class="error-text">{{ error }}</p>
  <StandingsImpact :impact="impact" @close="dismissImpact" />
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import TeamLogo from '../components/TeamLogo.vue'
import MatchDateTimeCells from '../components/MatchDateTimeCells.vue'
import MatchScoreCells from '../components/MatchScoreCells.vue'
import MatchStatusSelect from '../components/MatchStatusSelect.vue'
import { competitionBadgeClass, competitionLink } from '../utils/competitionBadge'
import { penaltiesNeeded, teamOptionsFor as teamOptionsAmong } from '../utils/matchEdit'
import { useMatchEdits } from '../composables/useMatchEdits'
import TeamSelect from '../components/TeamSelect.vue'
import StandingsImpact from '../components/StandingsImpact.vue'
import MatchForms from '../components/MatchForms.vue'
import PredictionBadge from '../components/PredictionBadge.vue'
import { usePredictions } from '../composables/usePredictions.js'
import { useTeamForms } from '../composables/useTeamForms.js'
import SwapHomeButton from '../components/SwapHomeButton.vue'
import RivalryManager from '../components/RivalryManager.vue'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'

function isContinental(m) {
  return m.competitionCode === 'LDC' || m.competitionCode === 'EL' || m.competitionCode === 'EC'
}

// Rang au championnat national de l'equipe (fourni par l'API, meme pour une coupe).
function formatRank(rank) {
  return rank === 1 ? '1er' : `${rank}e`
}

function leagueRankTitle(match, rank) {
  const where = match.competitionType === 'CONTINENTAL_CUP' ? 'de la phase de ligue' : 'du championnat'
  return `${formatRank(rank)} au classement ${where}`
}

const PAGE_SIZE = 20

// Changements FlashScore en attente de validation (lus en base, sans appel a FlashScore).
const flashscorePending = ref(0)
async function loadFlashscorePending() {
  try {
    flashscorePending.value = (await api.getFlashscoreStatus()).proposals.length
  } catch (e) {
    // Pastille accessoire : la page reste utilisable, l'echec est seulement trace.
    console.warn('[calendrier] nombre de changements FlashScore indisponible', e?.message)
    flashscorePending.value = 0
  }
}

// Pronostics maison des matchs de championnat (colonne Pronostic).
const { predictions, loadPredictions } = usePredictions()
// Forme des deux equipes, a cote du pronostic.
const { forms, loadMatchForms } = useTeamForms()

const matches = ref([])
const teams = ref([])
const { loading, error: loadError, loaded, run: runLoad } = useLoader('Impossible de charger le calendrier.')
// Championnats par defaut (le plus gros volume) : evite de charger d'un coup
// les ~8000 matchs a venir toutes competitions confondues.
const typeFilter = ref('league')
const currentPage = ref(0)
const totalCount = ref(0)

const totalPages = computed(() => Math.max(1, Math.ceil(totalCount.value / PAGE_SIZE)))

const { edits, error, saving, resetEdits, dirtyMatches, rowClass, saveMatch, saveAll, deleteMatch, impact, dismissImpact } = useMatchEdits({
  teams,
  reload: load
})

function hasOtherLegs(m) {
  return m.knockout && (m.knockout.otherLegsGoals1 > 0 || m.knockout.otherLegsGoals2 > 0)
}

function aggregateLabel(m) {
  const e = edits[m.id]
  return `${e.score1 + m.knockout.otherLegsGoals1} – ${e.score2 + m.knockout.otherLegsGoals2}`
}

// Clubs du pays de la competition du match (tous pour une coupe d'Europe), cf. utils/matchEdit.
function teamOptionsFor(m, currentId) {
  return teamOptionsAmong(teams.value, m.competitionCountry, currentId)
}

let teamsLoaded = false

function load() {
  return runLoad(async () => {
    const [page, teamList] = await Promise.all([
      api.getUpcomingMatches({ page: currentPage.value, size: PAGE_SIZE, filter: typeFilter.value }),
      teamsLoaded ? Promise.resolve(teams.value) : api.getTeams()
    ])
    matches.value = page.items
    totalCount.value = page.totalCount
    teams.value = teamList
    teamsLoaded = true

    resetEdits(matches.value)
    void loadPredictions(matches.value)
    void loadMatchForms(matches.value)
  })
}

// Icones de rivalite a jour, sauf si une saisie est en cours (le rechargement l'effacerait).
function onRivalriesChanged() {
  if (!dirtyMatches.value.length) void load()
}

function onFilterChange() {
  currentPage.value = 0
  void load()
}

function prevPage() {
  if (currentPage.value === 0) return
  currentPage.value--
  void load()
}

function nextPage() {
  if (currentPage.value >= totalPages.value - 1) return
  currentPage.value++
  void load()
}

onMounted(() => {
  void load()
  void loadFlashscorePending()
})
</script>

<style scoped>
.pending-badge {
  display: inline-block;
  min-width: 1.5em;
  margin-left: 6px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--danger);
  color: #fff;
  font-size: 0.75rem;
  text-align: center;
}

.penalty-label {
  text-align: right;
  color: var(--text-muted);
  font-size: 0.85em;
  font-weight: 600;
}

.featured-match {
  margin-left: 4px;
  cursor: help;
}

.league-rank {
  min-width: 2.4em;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--primary-soft);
  color: var(--primary-dark);
  font-size: 0.75em;
  font-weight: 700;
  text-align: center;
  white-space: nowrap;
}

.page-info {
  color: var(--text-muted);
  font-size: 0.9em;
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin: 16px 0;
}
</style>
