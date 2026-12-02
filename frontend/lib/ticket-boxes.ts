/** "YG-0042" -> ["Y","G","0","0","4","2"]: one box per printed character. Null for older, non-sequential numbers. */
export function ticketBoxes(ticketNumber: string | null | undefined) {
  const match = ticketNumber?.match(/^YG-?(\d+)$/)
  return match ? ['Y', 'G', ...match[1]] : null
}
