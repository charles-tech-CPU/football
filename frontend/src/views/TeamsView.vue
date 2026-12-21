<template>
  <section class="hero">
    <span class="hero-eyebrow">Clubs</span>
    <h1>Équipes</h1>
  </section>

  <div class="filters">
    <input v-model="search" aria-label="Filtrer par nom ou pays" placeholder="Filtrer par nom ou pays..." />
  </div>

  <details class="add-form" @toggle="showDuplicates = $event.target.open">
    <summary>🔍 Doublons probables</summary>
    <TeamDuplicates v-if="showDuplicates" @merged="load" />
  </details>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <p v-if="renameSuccess">{{ renameSuccess }}</p>

  <table v-if="filtered.length">
    <thead>
      <tr>
        <th>Nom</th>
        <th>Pays</th>
        <th>Actions</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="t in filtered" :key="t.id">
        <td>
          <span class="team-cell">
            <TeamLogo :name="t.name" :country="t.country" :logo-path="t.logoPath" />
            <form v-if="editing.id === t.id" class="rename-form" @submit.prevent="submitRename(t)" @keydown.esc="cancelRename">
              <input v-model="editing.name" v-focus :aria-label="`Nouveau nom de ${t.name}`" maxlength="150" required />
              <button type="submit" :disabled="editing.busy">Enregistrer</button>
              <button type="button" class="action-btn--secondary" @click="cancelRename">Annuler</button>
            </form>
            <router-link v-else :to="`/equipes/${t.id}`" class="team-chip team-link" :style="chipStyle(t.country)">{{ t.name }}</router-link>
          </span>
          <p v-if="editing.id === t.id && editing.error" class="error-text">{{ editing.error }}</p>
        </td>
        <td>
          <span v-if="t.country" class="team-country">
            <FlagIcon :country="t.country" />
            {{ canonicalCountry(t.country) }}
          </span>
          <span v-else>—</span>
        </td>
        <td>
          <span v-if="isClub(t)" class="team-actions">
            <button v-if="editing.id !== t.id" type="button" class="action-btn--secondary" :aria-label="`Modifier le nom de ${t.name}`" @click="startRename(t)">✏️ Modifier</button>
            <LogoUpload :team-id="t.id" :label="t.logoPath ? '🖼️ Changer le logo' : '🖼️ Ajouter le logo'" @uploaded="updated => Object.assign(t, updated)" />
          </span>
        </td>
      </tr>
    </tbody>
  </table>
  <p v-else-if="loaded && !loadError" class="empty-state">
    {{ teams.length ? 'Aucune équipe ne correspond à ce filtre.' : 'Aucune équipe pour l’instant : ajoute la première ci-dessous.' }}
  </p>
  <p v-if="loaded && !loadError">{{ teams.length }} équipes au total.</p>

  <h2>Ajouter une équipe</h2>
  <form class="inline" @submit.prevent="submit">
    <input v-model="form.name" aria-label="Nom du club" placeholder="Nom du club" required />
    <input v-model="form.country" aria-label="Pays" placeholder="Pays" />
    <button type="submit">Ajouter</button>
  </form>
  <p v-if="error" class="error-text">{{ error }}</p>

  <details class="add-form">
    <summary>Fusionner deux équipes en doublon</summary>
    <p class="section-intro">
      Le fichier source utilise parfois un libellé légèrement différent pour le même club
      (ex : "VLLAZNIA" / "VLLAZINA"). Choisis l'équipe à supprimer et celle à conserver :
      tous ses matchs sont réaffectés avant suppression.
    </p>
    <form class="inline" @submit.prevent="submitMerge">
      <TeamSelect v-model="mergeForm.sourceId" :teams="mergeChoices" aria-label="Club à fusionner" placeholder="Équipe à supprimer (doublon)" required />
      <TeamSelect v-model="mergeForm.targetId" :teams="mergeChoices" aria-label="Club cible" placeholder="Équipe à conserver" required />
      <button type="submit">Fusionner</button>
    </form>
    <p v-if="mergeError" class="error-text">{{ mergeError }}</p>
    <p v-if="mergeSuccess">{{ mergeSuccess }}</p>
  </details>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import TeamLogo from '../components/TeamLogo.vue'
import LogoUpload from '../components/LogoUpload.vue'
import TeamDuplicates from '../components/TeamDuplicates.vue'
import TeamSelect from '../components/TeamSelect.vue'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import { clubName, isClub } from '../utils/clubs'
import { canonicalCountry } from '../utils/countryFlags'
import { teamCountryStyle } from '../utils/teamColors'

const teams = ref([])
const { loading, error: loadError, loaded, run: runLoad } = useLoader('Impossible de charger les équipes.')
const error = ref('')
const search = ref('')
const form = reactive({ name: '', country: '' })

// Renommage en ligne, un club a la fois.
const editing = reactive({ id: null, name: '', error: '', busy: false })
const renameSuccess = ref('')
const vFocus = { mounted: el => el.focus() }

// Recherche des doublons lancee a l'ouverture de la section seulement.
const showDuplicates = ref(false)

const mergeForm = reactive({ sourceId: '', targetId: '' })
// Le pays est ajoute au nom pour distinguer les homonymes lors d'une fusion.
const mergeChoices = computed(() => teams.value.map(t => ({ id: t.id, name: `${t.name} (${canonicalCountry(t.country) ?? '—'})` })))
const mergeError = ref('')
const mergeSuccess = ref('')

const filtered = computed(() => {
  const q = search.value.trim().toLowerCase()
  if (!q) return teams.value
  return teams.value.filter(t => t.name.toLowerCase().includes(q) || (t.country ?? '').toLowerCase().includes(q))
})

function chipStyle(country) {
  const { bg, fg } = teamCountryStyle(country)
  return { backgroundColor: bg, color: fg }
}

function load() {
  return runLoad(async () => {
    teams.value = await api.getTeams()
  })
}

async function submit() {
  error.value = ''
  try {
    await api.createTeam({ ...form, name: form.name.toUpperCase(), country: form.country || null })
    form.name = ''
    form.country = ''
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, "Erreur lors de la création.")
  }
}

function startRename(team) {
  renameSuccess.value = ''
  Object.assign(editing, { id: team.id, name: team.name, error: '' })
}

function cancelRename() {
  editing.id = null
}

async function submitRename(team) {
  const previous = team.name
  const name = clubName(editing.name)
  if (name === previous) {
    cancelRename()
    return
  }
  editing.busy = true
  editing.error = ''
  try {
    Object.assign(team, await api.updateTeam(team.id, { name, country: team.country }))
    renameSuccess.value = `"${previous}" s'appelle maintenant "${team.name}".`
    cancelRename()
  } catch (e) {
    editing.error = apiErrorMessage(e, 'Erreur lors du renommage.')
  } finally {
    editing.busy = false
  }
}

async function submitMerge() {
  mergeError.value = ''
  mergeSuccess.value = ''
  if (mergeForm.sourceId === mergeForm.targetId) {
    mergeError.value = 'Choisis deux équipes différentes.'
    return
  }
  const source = teams.value.find(t => t.id === mergeForm.sourceId)
  const target = teams.value.find(t => t.id === mergeForm.targetId)
  try {
    await api.mergeTeam(mergeForm.sourceId, mergeForm.targetId)
    mergeSuccess.value = `"${source?.name}" a été fusionnée dans "${target?.name}".`
    mergeForm.sourceId = ''
    mergeForm.targetId = ''
    await load()
  } catch (e) {
    mergeError.value = apiErrorMessage(e, 'Erreur lors de la fusion.')
  }
}

onMounted(load)
</script>

<style scoped>
.rename-form,
.team-actions {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
</style>
