<template>
  <span v-if="prediction" class="prediction" :title="title" :aria-label="title">
    <span class="prediction-main">
      <span class="prediction-fav">{{ favorite }}</span>
      <span
        v-if="prediction.correct != null"
        class="prediction-verdict"
        :class="prediction.correct ? 'is-right' : 'is-wrong'"
        aria-hidden="true"
      >{{ prediction.correct ? '✓' : '✗' }}</span>
    </span>
    <span class="prediction-bar" aria-hidden="true">
      <span class="seg seg-home" :class="{ fav: prediction.predicted === 'HOME' }" :style="{ width: `${pct.home}%` }"></span>
      <span class="seg seg-draw" :class="{ fav: prediction.predicted === 'DRAW' }" :style="{ width: `${pct.draw}%` }"></span>
      <span class="seg seg-away" :class="{ fav: prediction.predicted === 'AWAY' }" :style="{ width: `${pct.away}%` }"></span>
    </span>
    <span class="prediction-split" aria-hidden="true">
      <span :class="{ fav: prediction.predicted === 'HOME' }">{{ pct.home }}</span> ·
      <span :class="{ fav: prediction.predicted === 'DRAW' }">{{ pct.draw }}</span> ·
      <span :class="{ fav: prediction.predicted === 'AWAY' }">{{ pct.away }}</span>
    </span>
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { favoriteLabel, percentages, predictionTitle } from '../utils/predictions.js'

// Pronostic maison d'un match de championnat : favori en evidence, trois issues en petit
// (domicile · nul · exterieur) et, une fois le match joue, le verdict ✓ / ✗.
const props = defineProps({
  prediction: { type: Object, default: null },
  team1Name: { type: String, required: true },
  team2Name: { type: String, required: true }
})

const pct = computed(() => percentages(props.prediction))
const favorite = computed(() => favoriteLabel(props.prediction, props.team1Name, props.team2Name))
const title = computed(() => predictionTitle(props.prediction, props.team1Name, props.team2Name))
</script>

<style scoped>
.prediction {
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  min-width: 92px;
  font-variant-numeric: tabular-nums;
  cursor: help;
}

.prediction-main {
  display: flex;
  align-items: center;
  gap: 6px;
}

.prediction-fav {
  font-weight: 700;
  font-size: 0.85rem;
  white-space: nowrap;
  max-width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.prediction-verdict {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  font-size: 0.7rem;
  font-weight: 800;
  color: #fff;
}

.prediction-verdict.is-right {
  background: #16a34a;
}

.prediction-verdict.is-wrong {
  background: #dc2626;
}

.prediction-bar {
  display: flex;
  height: 4px;
  border-radius: 2px;
  overflow: hidden;
  background: var(--surface-muted);
}

.seg {
  opacity: 0.35;
}

.seg.fav {
  opacity: 1;
}

.seg-home {
  background: var(--primary);
}

.seg-draw {
  background: #9ca3af;
}

.seg-away {
  background: var(--accent);
}

.prediction-split {
  font-size: 0.72rem;
  color: var(--text-muted);
}

.prediction-split .fav {
  color: var(--text);
  font-weight: 700;
}
</style>
