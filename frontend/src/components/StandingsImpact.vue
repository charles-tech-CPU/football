<template>
  <aside v-if="impact.length" class="standings-impact" aria-live="polite">
    <header class="impact-head">
      <strong>Impact au classement</strong>
      <button type="button" class="impact-close" aria-label="Fermer l'encart" title="Fermer" @click="emit('close')">×</button>
    </header>
    <section v-for="g in impact" :key="g.key" class="impact-group">
      <h4 v-if="g.competitionName">{{ g.competitionName }}</h4>
      <ul>
        <li v-for="t in g.teams" :key="t.teamId" :class="`trend-${rankTrend(t.rankBefore, t.rankAfter)}`">
          <TeamLogo :name="t.teamName" :country="t.teamCountry" :logo-path="t.teamLogoPath" />
          <span class="impact-team">{{ t.teamName }}</span>
          <span class="impact-rank">
            {{ rankLabel(t.rankBefore) }} → <b>{{ rankLabel(t.rankAfter) }}</b>
            <span class="impact-arrow" aria-hidden="true">{{ ARROWS[rankTrend(t.rankBefore, t.rankAfter)] }}</span>
          </span>
          <span class="impact-points">{{ t.pointsBefore }} → <b>{{ t.pointsAfter }}</b> pts</span>
        </li>
      </ul>
    </section>
  </aside>
</template>

<script setup>
import TeamLogo from './TeamLogo.vue'
import { formatRank } from '../utils/ranking.js'
import { rankTrend } from '../utils/standingsImpact.js'

defineProps({
  impact: { type: Array, default: () => [] }
})
const emit = defineEmits(['close'])

const ARROWS = { up: '▲', down: '▼', same: '' }

function rankLabel(rank) {
  return rank == null ? '—' : formatRank(rank)
}
</script>

<style scoped>
.standings-impact {
  /* Flottant : visible quelle que soit la ligne saisie dans une longue liste. */
  position: fixed;
  right: 16px;
  bottom: 16px;
  z-index: 50;
  width: min(520px, calc(100vw - 32px));
  max-height: 60vh;
  overflow-y: auto;
  padding: 12px 16px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-left: 4px solid var(--primary);
  border-radius: var(--radius);
  box-shadow: var(--shadow-lg);
}

.impact-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.impact-close {
  border: none;
  background: none;
  font-size: 1.3rem;
  line-height: 1;
  cursor: pointer;
  color: var(--text-muted);
  padding: 2px 6px;
}

.impact-close:hover {
  color: var(--text);
}

.impact-group h4 {
  margin: 8px 0 4px;
  font-size: 0.8rem;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.impact-group ul {
  list-style: none;
  margin: 0;
  padding: 0;
}

.impact-group li {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto auto;
  align-items: center;
  gap: 10px;
  padding: 4px 0;
  font-variant-numeric: tabular-nums;
}

.impact-team {
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.impact-rank,
.impact-points {
  white-space: nowrap;
  color: var(--text-muted);
}

.impact-rank b,
.impact-points b {
  color: var(--text);
}

.impact-arrow {
  display: inline-block;
  width: 1em;
  font-size: 0.75rem;
}

.trend-up .impact-arrow {
  color: var(--primary);
}

.trend-down .impact-arrow {
  color: var(--danger);
}
</style>
