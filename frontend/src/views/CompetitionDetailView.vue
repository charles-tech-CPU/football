<template>
  <section class="hero" :class="competition ? `hero--${competition.code.toLowerCase()}` : null">
    <router-link class="back-link" to="/">← Toutes les compétitions</router-link>
    <div class="page-header">
      <span class="continental-mark">★</span>
      <h1>{{ competition?.name ?? (notFound ? 'Compétition introuvable' : '…') }}</h1>
    </div>
    <div v-if="competition" class="hero-meta">
      <span class="hero-chip">🏆 Coupe d'Europe</span>
      <span class="hero-chip">📅 Saison {{ competition.season }}</span>
      <span v-if="competition.closedAt" class="hero-chip">🔒 Clôturée</span>
    </div>
  </section>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />
  <p v-if="notFound" class="empty-state">
    Cette compétition n'existe pas (ou plus) : reviens à <router-link to="/">la liste des compétitions</router-link>.
  </p>

  <div v-if="competition" class="tab-bar">
    <button class="tab-btn" :class="{ active: activeTab === 'classement' }" @click="activeTab = 'classement'">Classement</button>
    <button class="tab-btn" :class="{ active: activeTab === 'resultats' }" @click="activeTab = 'resultats'">Résultats</button>
    <button class="tab-btn" :class="{ active: activeTab === 'qualifs' }" @click="activeTab = 'qualifs'">Qualifications</button>
    <button class="tab-btn" :class="{ active: activeTab === 'finale' }" @click="activeTab = 'finale'">Phase finale</button>
  </div>

  <template v-if="competition">
    <template v-if="activeTab === 'classement'">
      <StandingsTable
        :rows="leaguePhaseStandings"
        :show-base-legend="false"
        :show-flags="true"
        :forms="competition.closedAt ? null : forms"
        :rank-bands="[{ count: 8, class: 'standing-blue' }, { count: 16, class: 'standing-green' }]"
      />
      <ul v-if="leaguePhaseStandings.length" class="standings-legend">
        <li><span class="legend-swatch legend-blue"></span>1re-8e : qualifié direct (8es de finale)</li>
        <li><span class="legend-swatch legend-green"></span>9e-24e : barrage</li>
        <li><span class="legend-swatch legend-red"></span>25e-36e : éliminé</li>
      </ul>
      <p v-if="!leaguePhaseStandings.length" class="section-intro">
        Aucun match de phase de ligue joué pour l'instant.
      </p>
    </template>

    <template v-else-if="activeTab === 'resultats'">
      <ResultsGrid
        :competition-id="competition.id"
        :round-includes="['PHASE DE LIGUE']"
        round="PHASE DE LIGUE"
        :show-flags="true"
        allow-add
        default-round-label="PHASE DE LIGUE"
      />
    </template>

    <template v-else-if="activeTab === 'qualifs'">
      <CupBracket
        :competition-id="competition.id"
        :round-includes="['QUALIF', 'BARRAGE']"
        :explicit-rounds="[
          { frag: '1ER TOUR', label: '1er tour qualificatif' },
          { frag: '2E TOUR', label: '2e tour qualificatif' },
          { frag: '3E TOUR', label: '3e tour qualificatif' },
          { frag: 'BARRAGE', label: 'Barrage' }
        ]"
        :show-flags="true"
      />
    </template>

    <template v-else-if="activeTab === 'finale'">
      <CupBracket
        :competition-id="competition.id"
        :round-includes="['FINALE', 'SEIZIEME', 'HUITIEME', 'HUITEME', 'QUART', 'DEMI']"
        :show-flags="true"
      />
      <ClosurePanel :competition="competition" @changed="load" />
    </template>
  </template>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import api from '../services/api'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import { useTeamForms } from '../composables/useTeamForms.js'
import CupBracket from '../components/CupBracket.vue'
import StandingsTable from '../components/StandingsTable.vue'
import ResultsGrid from '../components/ResultsGrid.vue'
import ClosurePanel from '../components/ClosurePanel.vue'

const props = defineProps({
  id: { type: [String, Number], required: true }
})

const competition = ref(null)
const activeTab = ref('classement')
const leaguePhaseStandings = ref([])
const { forms, loadForms } = useTeamForms()

const { loading, error: loadError, loaded, run } = useLoader('Impossible de charger la compétition.')
const notFound = computed(() => loaded.value && !loadError.value && !competition.value)

function load() {
  const competitionId = Number(props.id)
  return run(async () => {
    const competitions = await api.getCompetitions()
    competition.value = competitions.find(c => c.id === competitionId) ?? null
    leaguePhaseStandings.value = competition.value
      ? await api.getStandings(competition.value.id, 'PHASE DE LIGUE')
      : []
    void loadForms(competition.value?.closedAt ? [] : leaguePhaseStandings.value.map(r => r.teamId))
  })
}

watch(() => props.id, load)
onMounted(load)
</script>
