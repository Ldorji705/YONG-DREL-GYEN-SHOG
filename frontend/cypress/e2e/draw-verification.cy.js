// Draw fairness evidence page for a COMPLETED draw (existing draws in the local stack).
describe('Draw verification', () => {
  let data

  before(() => {
    cy.fixture('testData').then((d) => { data = d })
  })

  it('shows that a completed draw passed every fairness check', () => {
    cy.login(data.student.email, data.student.password)
    cy.visit('/student/results')
    cy.get('[data-cy=published-result]').should('have.length.at.least', 1)

    cy.get('[data-cy=draw-evidence-link]').first().click()

    cy.location('pathname').should('match', /^\/student\/results\/[0-9a-f-]{36}$/)
    cy.get('[data-cy=fairness-verdict]').should('have.text', data.messages.drawPassed)
    cy.get('[data-cy=fairness-check]').should('have.length.at.least', 3)
      .each(($check) => expect($check).to.have.class('is-ok'))
    cy.screenshot('draw-verification-passed')
  })

  it('asks a logged-out visitor to sign in before showing the evidence', () => {
    cy.clearCookies()
    cy.visit('/results')
    cy.get('[data-cy=draw-evidence-link]').first().click()

    cy.location('pathname').should('match', /^\/results\/[0-9a-f-]{36}$/)
    cy.contains('a', 'Sign in to see how this draw was checked').should('have.attr', 'href', '/login')
    cy.get('[data-cy=fairness-verdict]').should('not.exist')
    cy.screenshot('draw-verification-signed-out')
  })
})
