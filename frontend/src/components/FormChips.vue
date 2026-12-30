<template>
  <div>
    <ul v-if="matches.length" class="form-chips" :class="{ 'form-chips--small': small }" :aria-label="listLabel">
      <li v-for="f in matches" :key="f.matchId">
        <!-- Bouton : l'info-bulle s'ouvre aussi au clavier et au toucher. -->
        <button
          type="button"
          class="form-chip"
          :class="`form-${f.result}`"
          :aria-label="formTooltip(f, teamName)"
          @mouseenter="show($event, f)"
          @mouseleave="hide"
          @focus="show($event, f)"
          @blur="hide"
          @click="show($event, f)"
        >
          <span aria-hidden="true">{{ FORM_ICONS[f.result] }}</span>
        </button>
      </li>
    </ul>
    <span v-else class="form-empty" title="Aucun match joué">—</span>
    <Teleport to="body">
      <div v-if="tip" class="form-tip" :style="tip.style" aria-hidden="true">{{ tip.text }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { FORM_ICONS, formTooltip, inChronologicalOrder } from '../utils/teamForm.js'

// Pastilles des derniers resultats d'une equipe (fiche club, classements, matchs a venir), score au
// survol, au clic ou au clavier. `form` arrive de l'API du plus recent au plus ancien,
// affichee dans l'ordre chronologique (le plus recent a droite).
const props = defineProps({
  form: { type: Array, default: () => [] },
  teamName: { type: String, required: true },
  small: { type: Boolean, default: false }
})

const matches = computed(() => inChronologicalOrder(props.form))
const listLabel = computed(() => `Forme de ${props.teamName}, du plus ancien au plus récent`)

// Info-bulle affichee hors du tableau (Teleport), qui la couperait ; gardee dans la largeur de l'ecran.
const TIP_HALF_WIDTH = 160
const TIP_MIN_SPACE_ABOVE = 70
const tip = ref(null)

function show(event, f) {
  const r = event.currentTarget.getBoundingClientRect()
  const half = Math.min(TIP_HALF_WIDTH, window.innerWidth / 2 - 8)
  const center = Math.min(Math.max(r.left + r.width / 2, half + 8), window.innerWidth - half - 8)
  const style = { left: `${center}px` }
  if (r.top < TIP_MIN_SPACE_ABOVE) style.top = `${r.bottom + 8}px`
  else style.bottom = `${window.innerHeight - r.top + 8}px`
  tip.value = { text: formTooltip(f, props.teamName), style }
  window.addEventListener('scroll', hide, true)
}

function hide() {
  tip.value = null
  window.removeEventListener('scroll', hide, true)
}

onBeforeUnmount(hide)
</script>

<style scoped>
.form-chips {
  display: flex;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.form-chip {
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
  cursor: help;
}

.form-chips--small {
  gap: 3px;
}

.form-chips--small .form-chip {
  width: 18px;
  height: 18px;
  font-size: 0.7rem;
  line-height: 1;
}

.form-chip:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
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

.form-empty {
  color: var(--text-muted);
}

.form-tip {
  position: fixed;
  z-index: 1100;
  transform: translateX(-50%);
  width: max-content;
  max-width: min(320px, calc(100vw - 16px));
  padding: 6px 10px;
  border-radius: 8px;
  background: var(--pitch-900);
  color: #fff;
  font-size: 0.8rem;
  font-weight: 500;
  text-align: center;
  pointer-events: none;
}
</style>
