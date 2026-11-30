import { formatShortDate, formatTime } from './format.js'

// Ecran FlashScore : libelles du journal d'import et des changements proposes.

export const LOG_SECTIONS = [
  { kind: 'PAGE_ERROR', title: 'Pages en échec' },
  { kind: 'UNKNOWN_TEAM', title: 'Clubs non reconnus' },
  { kind: 'PROPOSED', title: 'Changements à valider' },
  { kind: 'UPDATED', title: 'Matchs mis à jour' },
  { kind: 'CREATED', title: 'Matchs ajoutés' },
  { kind: 'NOT_CREATED', title: 'Matchs absents non ajoutés' },
  { kind: 'INFO', title: 'Informations' }
]

export const RUN_STATUS = {
  RUNNING: 'en cours',
  SUCCESS: 'réussi',
  PARTIAL: 'réussi en partie',
  FAILED: 'en échec'
}

// Journal regroupe par type, dans l'ordre des sections (sections vides omises).
export function groupLogs(logs) {
  return LOG_SECTIONS
    .map(s => ({ ...s, lines: logs.filter(l => l.kind === s.kind) }))
    .filter(s => s.lines.length)
}

// "sam. 6 déc. 21:00", "reporté", "sans date".
export function slotLabel(date, time, status) {
  if (status === 'POSTPONED') return date ? `reporté (${formatShortDate(date)})` : 'reporté'
  if (!date) return 'sans date'
  return [formatShortDate(date), formatTime(time)].filter(Boolean).join(' ')
}
