<template>
  <template v-if="profile">
    <section class="hero">
      <span class="hero-eyebrow">
        <FlagIcon v-if="profile.team.country" :country="profile.team.country" />
        {{ profile.team.country ?? 'Club' }}
      </span>
      <h1 class="team-title">
        <TeamLogo :name="profile.team.name" :country="profile.team.country" :logo-path="profile.team.logoPath" />
        {{ profile.team.name }}
      </h1>
      <router-link :to="{ name: 'head-to-head', query: { equipe1: profile.team.id } }" class="h2h-link">⚔️ Tête-à-tête avec une autre équipe</router-link>
      <LogoUpload :team-id="profile.team.id" @uploaded="t => { profile.team.logoPath = t.logoPath }" />

      <div class="hero-stats">
        <div v-if="profile.league" class="hero-stat">
          <span class="hero-stat-value">{{ profile.league.rank ? formatRank(profile.league.rank) : '—' }}</span>
          <span class="hero-stat-label">
            en championnat ({{ profile.league.teamCount }} clubs) · {{ profile.league.points }} pts
          </span>
        </div>
        <div v-if="profile.uefa" class="hero-stat">
          <span class="hero-stat-value">{{ formatRank(profile.uefa.rank) }}</span>
          <span class="hero-stat-label">
            au classement UEFA · {{ formatNumber(profile.uefa.total) }} pts
            <RankMove :rank="profile.uefa.rank" :start-rank="profile.uefa.startRank" />
          </span>
        </div>
        <div v-if="profile.streak" class="hero-stat">
          <span class="hero-stat-value">{{ profile.streak.length }}</span>
          <span class="hero-stat-label">{{ streakLabel(profile.streak) }}</span>
        </div>
        <div v-if="profile.form.length" class="hero-stat">
          <ul class="form-chips" aria-label="Forme, du plus récent au plus ancien">
            <li v-for="f in profile.form" :key="f.matchId">
              <!-- Bouton : l'info-bulle s'ouvre aussi au clavier et au toucher (focus). -->
              <button
                type="button"
                class="form-chip"
                :class="`form-${f.result}`"
                :data-tip="formTooltip(f, profile.team.name)"
                :aria-label="formTooltip(f, profile.team.name)"
              >
                <span aria-hidden="true">{{ FORM_ICONS[f.result] }}</span>
              </button>
            </li>
          </ul>
          <span class="hero-stat-label">
            Forme : {{ profile.form.length }} derniers matchs (le plus récent à gauche)
            · {{ formGoals.goalsFor }} but{{ formGoals.goalsFor > 1 ? 's' : '' }} marqué{{ formGoals.goalsFor > 1 ? 's' : '' }},
            {{ formGoals.goalsAgainst }} encaissé{{ formGoals.goalsAgainst > 1 ? 's' : '' }}
          </span>
        </div>
      </div>
    </section>

    <p v-if="profile.league" class="section-intro">
      <router-link :to="`/competitions/${profile.league.competitionId}`">{{ profile.league.competitionName }}</router-link>
      : {{ profile.league.played }} matchs joués, {{ profile.league.goalsFor }} buts marqués,
      {{ profile.league.goalsAgainst }} encaissés.
    </p>

    <h2>Prochains matchs</h2>
    <TeamMatchList v-if="profile.upcomingMatches.length" :matches="profile.upcomingMatches" :team-id="profile.team.id" />
    <p v-else class="empty-state">Aucun match à venir.</p>

    <h2>Derniers matchs</h2>
    <TeamMatchList v-if="profile.recentMatches.length" :matches="profile.recentMatches" :team-id="profile.team.id" />
    <p v-else class="empty-state">Aucun match joué.</p>

    <template v-if="profile.uefa">
      <h2>Coefficient UEFA</h2>
      <UefaHistoryChart v-if="history.length" :points="history" :title="profile.team.name" />
      <p v-else-if="historyError" class="error-text">{{ historyError }}</p>
    </template>
  </template>
  <LoadStatus v-else :loading="!error" :error="error" @retry="load" />
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import LoadStatus from '../components/LoadStatus.vue'
import TeamLogo from '../components/TeamLogo.vue'
import LogoUpload from '../components/LogoUpload.vue'
import RankMove from '../components/RankMove.vue'
import TeamMatchList from '../components/TeamMatchList.vue'
import UefaHistoryChart from '../components/UefaHistoryChart.vue'
import { formatRank } from '../utils/ranking'
import { FORM_ICONS, formTooltip, formTotals } from '../utils/teamForm.js'

const props = defineProps({
  id: { type: [String, Number], required: true }
})

const profile = ref(null)
const history = ref([])
const historyError = ref('')
const error = ref('')
const formGoals = computed(() => formTotals(profile.value?.form ?? []))

function formatNumber(v) {
  if (v == null) return '—'
  return Number.isInteger(v) ? String(v) : String(Number(v.toFixed(3)))
}

// Serie en cours, completee de la serie sans defaite quand elle est plus longue (ex: V V N V).
function streakLabel(streak) {
  const plural = streak.length > 1 ? 's' : ''
  const words = { W: `victoire${plural}`, D: `nul${plural}`, L: `défaite${plural}` }
  const unbeaten = streak.unbeaten > streak.length ? ` · ${streak.unbeaten} matchs sans défaite` : ''
  return `${words[streak.result]} de suite${unbeaten}`
}

async function load() {
  error.value = ''
  historyError.value = ''
  profile.value = null
  history.value = []
  try {
    profile.value = await api.getTeamProfile(props.id)
  } catch (e) {
    error.value = apiErrorMessage(e, 'Impossible de charger la fiche du club.')
    return
  }
  // Courbe UEFA a part : son echec ne doit pas masquer la fiche (ni passer inapercu).
  if (!profile.value.uefa) return
  try {
    history.value = await api.getClubUefaHistory(profile.value.uefa.rankingId)
  } catch (e) {
    historyError.value = apiErrorMessage(e, 'Impossible de charger l’historique du coefficient UEFA.')
  }
}

watch(() => props.id, load)
onMounted(load)
</script>

<style scoped>
.h2h-link {
  display: inline-block;
  margin-bottom: 12px;
  font-weight: 600;
}

.team-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.form-chips {
  display: flex;
  gap: 6px;
  margin: 0 0 6px;
  padding: 0;
  list-style: none;
}

.form-chip {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: none;
  border-radius: 50%;
  font: inherit;
  font-weight: 800;
  color: #fff;
  cursor: default;
}

.form-chip:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

/* Info-bulle : au survol, ou au toucher / clavier (focus). */
.form-chip::after {
  content: attr(data-tip);
  position: absolute;
  bottom: calc(100% + 8px);
  left: 50%;
  transform: translateX(-50%);
  width: max-content;
  max-width: min(320px, 80vw);
  padding: 6px 10px;
  border-radius: 8px;
  background: var(--pitch-900);
  color: #fff;
  font-size: 0.8rem;
  font-weight: 500;
  white-space: normal;
  text-align: center;
  pointer-events: none;
  opacity: 0;
  transition: opacity 0.12s;
  z-index: 10;
}

.form-chips li:first-child .form-chip::after {
  left: 0;
  transform: none;
}

.form-chip:hover::after,
.form-chip:focus::after {
  opacity: 1;
}

.form-W {
  background: #16a34a;
}

.form-D {
  background: #9ca3af;
}

.form-L {
  background: #dc2626;
}
</style>
