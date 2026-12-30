import axios from 'axios'
import { DEFAULT_TIMEOUT_MS, LONG_TIMEOUT_MS, describeFailedCall } from '../utils/apiError'

export { apiErrorMessage } from '../utils/apiError'

// Ports du backend : HTTP en LAN (http://<ip>), HTTPS via Tailscale
// (https://serveur-foyer.tail0af124.ts.net).
const PORT_BACKEND_HTTP = 8081
const PORT_BACKEND_HTTPS = 8381

// Le backend suit le protocole de la page : une page HTTPS qui appelle une API HTTP
// est bloquee par le navigateur ("contenu mixte").
const BACKEND_BASE_URL = window.location.protocol === 'https:'
  ? `https://${window.location.hostname}:${PORT_BACKEND_HTTPS}`
  : `http://${window.location.hostname}:${PORT_BACKEND_HTTP}`

// Delai explicite : sans lui, un backend ou un reseau qui ne repond plus laisse l'ecran
// en chargement indefiniment.
const api = axios.create({
  baseURL: `${BACKEND_BASE_URL}/api`,
  timeout: DEFAULT_TIMEOUT_MS
})
const LONG = { timeout: LONG_TIMEOUT_MS }

// Tout appel en echec est trace dans la console avec son contexte, puis renvoye a l'ecran
// appelant qui affiche le message (cf. apiErrorMessage).
api.interceptors.response.use(
  response => response,
  error => {
    console.error('[api] appel en échec', describeFailedCall(error))
    return Promise.reject(error)
  }
)

// Blasons des clubs : servis en statique par le backend sous /logos/<fichier>.
export function logoUrl(logoPath) {
  return logoPath ? `${BACKEND_BASE_URL}/logos/${logoPath}` : null
}

export default {
  getCompetitions: (params) => api.get('/competitions', { params }).then(r => r.data),
  // Avancement de tous les championnats et coupes d'Europe, en un seul appel.
  getCompetitionsProgress: () => api.get('/competitions/progress').then(r => r.data),
  createCompetition: (payload) => api.post('/competitions', payload).then(r => r.data),

  getTeams: (params) => api.get('/teams', { params }).then(r => r.data),
  createTeam: (payload) => api.post('/teams', payload).then(r => r.data),
  updateTeam: (id, payload) => api.put(`/teams/${id}`, payload).then(r => r.data),
  deleteTeam: (id) => api.delete(`/teams/${id}`),
  getTeamProfile: (id) => api.get(`/teams/${id}/profile`).then(r => r.data),
  // Forme (5 derniers matchs) de plusieurs equipes en un appel : { idEquipe: [matchs] }.
  getTeamForms: (teamIds) => api.get('/teams/forms', { params: { teamIds: teamIds.join(',') } }).then(r => r.data),
  getHeadToHeadBetween: (id, opponentId) =>
    api.get(`/teams/${id}/head-to-head`, { params: { opponentId } }).then(r => r.data),
  uploadTeamLogo: (id, file) => {
    const form = new FormData()
    form.append('file', file)
    return api.post(`/teams/${id}/logo`, form, LONG).then(r => r.data)
  },
  getDuplicateTeams: () => api.get('/teams/duplicates').then(r => r.data),
  mergeTeam: (id, intoId) => api.post(`/teams/${id}/merge`, null, { params: { intoId }, ...LONG }).then(r => r.data),

  getMatchesByCompetition: (competitionId) =>
    api.get('/matches', { params: { competitionId } }).then(r => r.data),
  getUpcomingMatches: (params) => api.get('/matches/upcoming', { params }).then(r => r.data),
  getPostponedMatches: () => api.get('/matches/postponed').then(r => r.data),
  getInternationalMatches: () => api.get('/matches/international').then(r => r.data),
  createMatch: (payload) => api.post('/matches', payload).then(r => r.data),
  updateMatch: (id, payload) => api.put(`/matches/${id}`, payload).then(r => r.data),
  deleteMatch: (id) => api.delete(`/matches/${id}`),
  getRivalries: () => api.get('/rivalries').then(r => r.data),
  createRivalry: (payload) => api.post('/rivalries', payload).then(r => r.data),
  deleteRivalry: (id) => api.delete(`/rivalries/${id}`),
  swapHomeAway: (id, reverseMatchIds) => api.post(`/matches/${id}/swap`, { reverseMatchIds }).then(r => r.data),

  // Pronostics maison (Elo) des matchs de championnat, et leur taux de reussite.
  getPredictions: (competitionIds) =>
    api.get('/predictions', { params: { competitionIds: competitionIds.join(',') } }).then(r => r.data),
  getPredictionAccuracy: () => api.get('/predictions/accuracy').then(r => r.data),

  // Import FlashScore : etat (dernier import, journal, propositions) lu en base, jamais sur FlashScore.
  getFlashscoreStatus: () => api.get('/flashscore').then(r => r.data),
  runFlashscoreImport: () => api.post('/flashscore/run').then(r => r.data),
  applyFlashscoreProposal: (id) => api.post(`/flashscore/proposals/${id}/apply`),
  rejectFlashscoreProposal: (id) => api.post(`/flashscore/proposals/${id}/reject`),
  applyAllFlashscoreProposals: () => api.post('/flashscore/proposals/apply-all', null, LONG).then(r => r.data),
  linkFlashscoreTeam: (payload) => api.post('/flashscore/team-links', payload),

  getStandings: (competitionId, round) =>
    api.get('/standings', { params: { competitionId, round } }).then(r => r.data),
  getProjectedStandings: (competitionId) =>
    api.get('/standings/projected', { params: { competitionId } }).then(r => r.data),
  getHeadToHead: (competitionId) =>
    api.get('/head-to-head', { params: { competitionId } }).then(r => r.data),

  getTeamStatuses: (competitionId) =>
    api.get('/team-status', { params: { competitionId } }).then(r => r.data),
  setTeamStatus: (competitionId, teamId, payload) =>
    api.put('/team-status', payload, { params: { competitionId, teamId } }).then(r => r.data),
  getClosure: (competitionId) => api.get(`/competitions/${competitionId}/closure`).then(r => r.data),
  closeCompetition: (competitionId, payload) =>
    api.post(`/competitions/${competitionId}/closure`, payload, LONG).then(r => r.data),
  createNextSeason: (competitionId, payload) =>
    api.post(`/competitions/${competitionId}/next-season`, payload, LONG).then(r => r.data),
  reopenCompetition: (competitionId) => api.delete(`/competitions/${competitionId}/closure`, LONG).then(r => r.data),
  updateQualificationSlots: (competitionId, payload) =>
    api.patch(`/competitions/${competitionId}/qualification-slots`, payload).then(r => r.data),

  getCompetitionStats: (competitionId) => api.get('/stats', { params: { competitionId } }).then(r => r.data),
  // countries : liste de pays (vide = tous les championnats)
  getAllLeaguesStats: (countries = []) =>
    api.get('/stats/leagues', { params: countries.length ? { countries: countries.join(',') } : {} }).then(r => r.data),
  getPalmaresScopes: () => api.get('/palmares/scopes').then(r => r.data),
  getPalmares: (scope) => api.get('/palmares', { params: { scope } }).then(r => r.data),

  getClubUefaRankings: () => api.get('/uefa-rankings/clubs').then(r => r.data),
  getCountryUefaRankings: () => api.get('/uefa-rankings/countries').then(r => r.data),
  getClubUefaHistory: (id) => api.get(`/uefa-rankings/clubs/${id}/history`).then(r => r.data),
  getCountryUefaHistory: (id) => api.get(`/uefa-rankings/countries/${id}/history`).then(r => r.data),

  getEuropeanSlots: (season) => api.get('/european-slots', { params: { season } }).then(r => r.data),
  generateEuropeanSlots: (season) => api.post('/european-slots/generate', null, { params: { season }, ...LONG }).then(r => r.data),
  fillEuropeanSlots: (season) => api.post('/european-slots/fill', null, { params: { season }, ...LONG }).then(r => r.data),
  createEuropeanSlot: (payload) => api.post('/european-slots', payload).then(r => r.data),
  updateEuropeanSlot: (id, payload) => api.put(`/european-slots/${id}`, payload).then(r => r.data),
  deleteEuropeanSlot: (id) => api.delete(`/european-slots/${id}`),

  getInternationalRanking: () => api.get('/international-ranking', LONG).then(r => r.data),
  getInternationalStats: (family) => api.get('/international-stats', { params: { family } }).then(r => r.data)
}
