// A signed-in student reserves one ticket for the test event and sees the confirmation.
describe('Ticket reservation', () => {
  let data

  before(() => {
    cy.fixture('testData').then((d) => { data = d })
  })

  it('reserves a ticket and shows the order confirmation', () => {
    cy.login(data.reservingStudent.email, data.reservingStudent.password)
    cy.visit('/student/lotteries')
    cy.contains('[data-cy=event-card]', data.event.title).click()
    cy.get('[data-cy=event-detail-title]').should('have.text', data.event.title)

    cy.get('[data-cy=reserve-button]').should('be.enabled').click()

    // Reserving also creates an order; the page shows its status and how long the hold lasts.
    cy.get('[data-cy=reservation-confirmation]', { timeout: 20000 })
      .should('be.visible')
      .invoke('text').should('match', /^Order [A-Z_]+ · Hold expires \d{4}-\d{2}-\d{2}T/)
    cy.get('[data-cy=view-order-link]').should('have.attr', 'href').and('match', /^\/student\/orders\/[0-9a-f-]{36}$/)
    cy.get('[data-cy=reservation-error]').should('not.exist')
    cy.screenshot('reservation-confirmed')
  })
})
