import type { Roadmap } from './content'

/** One chunk with every roadmap: the Learn page always shows them all, and 11 tiny requests are slower than one. */
export const roadmaps = Object.values(import.meta.glob<Roadmap>('../../../content/roadmaps/*.json', { eager: true, import: 'default' }))
  .sort((a, b) => a.title.localeCompare(b.title))
