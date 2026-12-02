// Student login form: success, wrong password, and client-side validation.
describe('Student login', () => {
  let data

  before(() => {
    cy.fixture('testData').then((d) => { data = d })
  })

  beforeEach(() => {
    cy.visit('/login')
  })

  it('logs in with valid details and opens the student dashboard', () => {
    cy.get('[data-cy=email-input]').type(data.student.email)
    cy.get('[data-cy=password-input]').type(data.student.password, { log: false })
    cy.get('[data-cy=auth-submit]').click()

    cy.location('pathname').should('eq', '/student/dashboard')
    cy.get('[data-cy=page-title]').should('contain.text', data.messages.dashboardTitle)
    cy.screenshot('login-success-dashboard')
  })

  it('shows an error and stays on the login page when the password is wrong', () => {
    cy.get('[data-cy=email-input]').type(data.student.email)
    cy.get('[data-cy=password-input]').type(data.wrongPassword, { log: false })
    cy.get('[data-cy=auth-submit]').click()

    cy.get('[data-cy=auth-notice]').should('be.visible').and('have.text', data.messages.invalidLogin)
    cy.location('pathname').should('eq', '/login')
    cy.screenshot('login-wrong-password')
  })

  it('shows validation messages when email and password are empty', () => {
    cy.get('[data-cy=auth-submit]').click()

    cy.get('[data-cy=email-error]').should('have.text', data.messages.emailRequired)
    cy.get('[data-cy=password-error]').should('have.text', data.messages.passwordRequired)
    cy.location('pathname').should('eq', '/login')
    cy.screenshot('login-empty-fields')
  })
})
