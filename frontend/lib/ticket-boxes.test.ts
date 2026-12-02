import { describe, expect, it } from 'vitest'
import { ticketBoxes } from './ticket-boxes'

describe('ticketBoxes', () => {
  it('gives one box per printed character, so the box count follows the event quantity', () => {
    expect(ticketBoxes('YG-07')).toEqual(['Y', 'G', '0', '7'])        // up to 99 tickets
    expect(ticketBoxes('YG-042')).toEqual(['Y', 'G', '0', '4', '2'])  // up to 999 tickets
    expect(ticketBoxes('YG-0001')).toHaveLength(6)                    // up to 9999 tickets
  })

  it('falls back for older random ticket numbers and missing numbers', () => {
    expect(ticketBoxes('YG-F135510389B84E5AB786CF5DEAC44A43')).toBeNull()
    expect(ticketBoxes(null)).toBeNull()
  })
})
