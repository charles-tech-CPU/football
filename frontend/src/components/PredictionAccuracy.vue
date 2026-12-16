<template>
  <section>
    <p class="section-intro">
      Pronostic maison de chaque match de championnat : un Elo recalculé sur la saison (avantage du terrain,
      écart de buts), figé avant le match à partir des seuls résultats des jours précédents. Un pronostic est
      « juste » quand l'issue la plus probable s'est produite ; un nul n'étant presque jamais l'issue la plus
      probable, la probabilité moyenne donnée au résultat réel complète la mesure.
    </p>
    <p v-if="total" class="accuracy-total">
      <strong>{{ formatPercent(total.rate) }}</strong> de pronostics justes
      ({{ total.correct }} sur {{ total.evaluated }} matchs) · probabilité moyenne du résultat réel
      {{ formatPercent(total.averageProbability) }}
    </p>
    <div v-if="rows.length" class="table-scroll">
      <table>
        <thead>
          <tr>
            <th>Championnat</th>
            <th v-if="multipleSeasons">Saison</th>
            <th class="num">Matchs</th>
            <th class="num">Justes</th>
            <th class="num">Réussite</th>
            <th class="num">Proba. moyenne du résultat</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in rows" :key="r.competitionId">
            <td>
              <router-link :to="`/competitions/${r.competitionId}`" class="team-cell">
                <FlagIcon v-if="r.country" :country="r.country" />
                {{ r.competitionName }}
              </router-link>
            </td>
            <td v-if="multipleSeasons">{{ r.season }}</td>
            <td class="num">{{ r.evaluated }}</td>
            <td class="num">{{ r.correct }}</td>
            <td class="num">
              <span class="rate-bar" aria-hidden="true"><span :style="{ width: formatPercent(r.rate) }"></span></span>
              {{ formatPercent(r.rate) }}
            </td>
            <td class="num">{{ formatPercent(r.averageProbability) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else-if="!loaded" class="loading-state" role="status">Chargement…</p>
    <p v-else-if="!error" class="empty-state">Aucun match de championnat pronostiqué et joué pour l'instant.</p>
    <p v-if="error" class="error-text">{{ error }}</p>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import FlagIcon from './FlagIcon.vue'

const rows = ref([])
const loaded = ref(false)
const error = ref('')

const multipleSeasons = computed(() => new Set(rows.value.map(r => r.season)).size > 1)

// Bilan tous championnats : moyenne ponderee par le nombre de matchs.
const total = computed(() => {
  const evaluated = rows.value.reduce((s, r) => s + r.evaluated, 0)
  if (!evaluated) return null
  const correct = rows.value.reduce((s, r) => s + r.correct, 0)
  const probability = rows.value.reduce((s, r) => s + r.averageProbability * r.evaluated, 0)
  return { evaluated, correct, rate: correct / evaluated, averageProbability: probability / evaluated }
})

function formatPercent(v) {
  return `${Math.round(v * 100)} %`
}

onMounted(async () => {
  try {
    rows.value = await api.getPredictionAccuracy()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Impossible de charger le bilan des pronostics.')
  } finally {
    loaded.value = true
  }
})
</script>

<style scoped>
.accuracy-total {
  font-size: 1.05rem;
}

.num {
  text-align: right;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.rate-bar {
  display: inline-block;
  width: 60px;
  height: 6px;
  margin-right: 6px;
  vertical-align: middle;
  border-radius: 3px;
  background: var(--surface-muted);
  overflow: hidden;
}

.rate-bar span {
  display: block;
  height: 100%;
  background: var(--primary);
}
</style>
