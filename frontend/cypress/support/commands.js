// Custom commands (cy.login) used by the specs.

/**
 * Logs in through the real login form, the way a student does, and waits for the dashboard.
 * cy.session() caches the session cookie per account, so the form is filled once per spec file,
 * then the cookie is restored and checked before each test that needs it.
 */
Cypress.Commands.add('login', (email, password) => {
  cy.session(['student', email], () => {
    cy.visit('/login')
    cy.get('[data-cy=email-input]').type(email)
    cy.get('[data-cy=password-input]').type(password, { log: false })
    cy.get('[data-cy=auth-submit]').click()
    cy.location('pathname').should('eq', '/student/dashboard')
  }, {
    validate() {
      // The session is still valid if the dashboard opens without a redirect to /login.
      cy.request({ url: '/student/dashboard', followRedirect: false }).its('status').should('eq', 200)
    },
  })
})
