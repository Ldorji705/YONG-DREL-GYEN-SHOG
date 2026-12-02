// Browsing lotteries as a signed-in student. Ticket availability is only shown to students.
describe('Lottery events', () => {
  let data

  before(() => {
    cy.fixture('testData').then((d) => { data = d })
  })

  beforeEach(() => {
    cy.login(data.student.email, data.student.password)
    cy.visit('/student/lotteries')
  })

  it('lists the test event on the lotteries page', () => {
    cy.get('[data-cy=event-card]').should('have.length.at.least', 1)
    cy.get('[data-cy=event-search]').type(data.event.title)

    cy.get('[data-cy=event-card]').should('have.length', 1)
      .find('[data-cy=event-title]').should('have.text', data.event.title)
    cy.screenshot('events-list-test-event')
  })

  it('opens the test event and shows its details and ticket availability', () => {
    cy.contains('[data-cy=event-card]', data.event.title).click()

    cy.location('pathname').should('match', /^\/student\/lotteries\/[0-9a-f-]{36}$/)
    cy.get('[data-cy=event-detail-title]').should('have.text', data.event.title)
    cy.get('[data-cy=event-price]').should('have.text', data.event.price)
    // "<available> of <capacity>", e.g. "982412 of 1000000"
    cy.get('[data-cy=ticket-availability]').invoke('text').then((text) => {
      const match = text.match(/^(\d+) of (\d+)$/)
      expect(match, `availability text "${text}"`).to.not.equal(null)
      expect(Number(match[2])).to.equal(data.event.capacity)
      expect(Number(match[1])).to.be.within(1, data.event.capacity)
    })
    cy.get('[data-cy=reserve-button]').should('be.enabled')
    cy.screenshot('event-details-availability')
  })
})
