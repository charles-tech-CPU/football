<template>
  <section class="hero">
    <span class="hero-eyebrow">Clubs</span>
    <h1>Mises à jour FlashScore</h1>
    <p class="section-intro">
      Chaque nuit à 1h, les pages « calendrier » publiques de FlashScore (championnats et coupes d'Europe)
      mettent à jour dates, horaires et reports. Les scores ne sont jamais importés. Un match que tu as modifié
      à la main n'est pas écrasé : le changement est proposé ici, à valider ou refuser.
    </p>
    <div class="filters">
      <button type="button" :disabled="status?.running || starting" @click="runNow">
        {{ status?.running ? 'Import en cours…' : 'Lancer l’import maintenant' }}
      </button>
      <router-link to="/calendrier" class="action-btn action-btn--secondary">← Calendrier</router-link>
    </div>
  </section>

  <LoadStatus v-if="!status" :loading="!error" :error="error" @retry="load" />
  <p v-else-if="error" class="error-text">{{ error }}</p>

  <template v-if="status">
    <h2>
      Changements à valider
      <span v-if="status.proposals.length" class="count-badge">{{ status.proposals.length }}</span>
    </h2>
    <template v-if="status.proposals.length">
      <div class="filters">
        <button type="button" :disabled="busy" @click="applyAll">Tout appliquer ({{ status.proposals.length }})</button>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>Compétition</th>
              <th>Journée</th>
              <th>Match</th>
              <th>Ta saisie</th>
              <th>FlashScore</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="p in status.proposals" :key="p.id">
              <td>
                <router-link :to="`/competitions/${p.competitionId}`">{{ p.competitionName }}</router-link>
              </td>
              <td>{{ p.roundLabel }}</td>
              <td>{{ p.team1Name }} – {{ p.team2Name }}</td>
              <td class="slot slot-old">{{ slotLabel(p.oldDate, p.oldTime, p.oldStatus) }}</td>
              <td class="slot slot-new">{{ slotLabel(p.newDate, p.newTime, p.newStatus) }}</td>
              <td class="actions">
                <button type="button" :disabled="busy" @click="apply(p)">Appliquer</button>
                <button type="button" class="action-btn--secondary" :disabled="busy" @click="reject(p)">Refuser</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
    <p v-else class="empty-state">Aucun changement en attente.</p>

    <h2>Dernier import</h2>
    <template v-if="status.lastRun">
      <p class="run-summary" :class="`run-${status.lastRun.status}`">
        <strong>{{ formatDateTime(status.lastRun.startedAt) }}</strong> ·
        {{ RUN_STATUS[status.lastRun.status] ?? status.lastRun.status }} ·
        {{ status.lastRun.pagesOk }} page{{ status.lastRun.pagesOk > 1 ? 's' : '' }} lue{{ status.lastRun.pagesOk > 1 ? 's' : '' }}
        <template v-if="status.lastRun.pagesFailed">, {{ status.lastRun.pagesFailed }} en échec</template>
        · {{ status.lastRun.updated }} mis à jour · {{ status.lastRun.created }} ajouté{{ status.lastRun.created > 1 ? 's' : '' }}
        · {{ status.lastRun.proposed }} à valider
      </p>

      <details v-for="g in logGroups" :key="g.kind" class="log-group" :open="g.kind === 'PAGE_ERROR' || g.kind === 'UNKNOWN_TEAM'">
        <summary>{{ g.title }} ({{ g.lines.length }})</summary>
        <ul v-if="g.kind === 'UNKNOWN_TEAM'" class="log-lines">
          <li v-for="l in g.lines" :key="l.id" class="unknown-team">
            <span>
              <strong>{{ l.flashscoreName }}</strong>
              <span class="muted"> · {{ l.competitionName }}</span>
            </span>
            <span v-if="l.linkedTeamName || linked[l.flashscoreId]" class="linked">
              ✓ associé à {{ linked[l.flashscoreId] ?? l.linkedTeamName }} (pris en compte au prochain import)
            </span>
            <span v-else class="link-form">
              <TeamSelect
                v-model="choices[l.flashscoreId]"
                :teams="teamsByCompetition[l.competitionId] ?? []"
                :aria-label="`Club de l'appli pour ${l.flashscoreName}`"
                placeholder="Club de l'appli…"
              />
              <button type="button" :disabled="!choices[l.flashscoreId] || busy" @click="linkTeam(l)">Associer</button>
            </span>
          </li>
        </ul>
        <ul v-else class="log-lines">
          <li v-for="l in g.lines" :key="l.id">
            <span v-if="l.competitionName" class="muted">{{ l.competitionName }} · </span>{{ l.message }}
          </li>
        </ul>
      </details>
      <p v-if="!logGroups.length" class="empty-state">Rien à signaler : tout était déjà à jour.</p>
    </template>
    <p v-else class="empty-state">Aucun import pour l'instant : le premier aura lieu cette nuit à 1h (ou lance-le maintenant).</p>
  </template>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import LoadStatus from '../components/LoadStatus.vue'
import TeamSelect from '../components/TeamSelect.vue'
import { groupLogs, RUN_STATUS, slotLabel } from '../utils/flashscore.js'

const status = ref(null)
const error = ref('')
const busy = ref(false)
const starting = ref(false)
const choices = reactive({})
const linked = reactive({})
const teamsByCompetition = reactive({})
let poll = null

const logGroups = computed(() => groupLogs(status.value?.logs ?? []))

function formatDateTime(value) {
  if (!value) return ''
  return new Date(value).toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short' })
}

async function load() {
  try {
    status.value = await api.getFlashscoreStatus()
    error.value = ''
    // Import en cours : on suit son avancement, sans jamais appeler FlashScore depuis la page.
    if (status.value.running && !poll) poll = setInterval(load, 5000)
    if (!status.value.running && poll) {
      clearInterval(poll)
      poll = null
    }
    for (const l of status.value.logs) {
      if (l.kind === 'UNKNOWN_TEAM' && !l.linkedTeamName) void loadTeams(l.competitionId)
    }
  } catch (e) {
    error.value = apiErrorMessage(e, 'Impossible de charger l’état de l’import FlashScore.')
  }
}

async function loadTeams(competitionId) {
  if (!competitionId || teamsByCompetition[competitionId]) return
  teamsByCompetition[competitionId] = []
  try {
    teamsByCompetition[competitionId] = await api.getTeams({ competitionId })
  } catch (e) {
    delete teamsByCompetition[competitionId]
    error.value = apiErrorMessage(e, 'Impossible de charger les clubs à associer.')
  }
}

async function act(action, failure) {
  busy.value = true
  error.value = ''
  try {
    await action()
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, failure)
  } finally {
    busy.value = false
  }
}

function apply(p) {
  return act(() => api.applyFlashscoreProposal(p.id), 'Impossible d’appliquer ce changement.')
}

function reject(p) {
  return act(() => api.rejectFlashscoreProposal(p.id), 'Impossible de refuser ce changement.')
}

function applyAll() {
  if (!window.confirm(`Appliquer les ${status.value.proposals.length} changements FlashScore ?`)) return
  return act(() => api.applyAllFlashscoreProposals(), 'Impossible d’appliquer les changements.')
}

async function linkTeam(l) {
  const teamId = choices[l.flashscoreId]
  const team = (teamsByCompetition[l.competitionId] ?? []).find(t => t.id === teamId)
  await act(async () => {
    await api.linkFlashscoreTeam({ flashscoreId: l.flashscoreId, flashscoreName: l.flashscoreName, teamId })
    linked[l.flashscoreId] = team?.name ?? 'ce club'
  }, 'Impossible d’associer ce club.')
}

async function runNow() {
  starting.value = true
  error.value = ''
  try {
    await api.runFlashscoreImport()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Impossible de lancer l’import.')
  } finally {
    starting.value = false
  }
  await load()
}

onMounted(load)
onBeforeUnmount(() => {
  if (poll) clearInterval(poll)
})
</script>

<style scoped>
.count-badge {
  display: inline-block;
  min-width: 1.6em;
  padding: 0 6px;
  margin-left: 6px;
  border-radius: 999px;
  background: var(--danger);
  color: #fff;
  font-size: 0.8rem;
  text-align: center;
  vertical-align: middle;
}

.slot {
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.slot-old {
  color: var(--text-muted);
  text-decoration: line-through;
}

.slot-new {
  font-weight: 600;
}

.actions {
  white-space: nowrap;
}

.actions button + button {
  margin-left: 6px;
}

.run-summary {
  padding: 10px 14px;
  border-radius: var(--radius);
  background: var(--surface);
  border-left: 4px solid var(--primary);
}

.run-PARTIAL {
  border-left-color: var(--gold);
}

.run-FAILED {
  border-left-color: var(--danger);
}

.log-group {
  margin: 8px 0;
  padding: 8px 14px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
}

.log-group summary {
  cursor: pointer;
  font-weight: 600;
}

.log-lines {
  margin: 8px 0 0;
  padding-left: 18px;
}

.log-lines li {
  margin: 4px 0;
}

.unknown-team {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
}

.link-form {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.linked {
  color: var(--primary-dark);
}

.muted {
  color: var(--text-muted);
}
</style>
