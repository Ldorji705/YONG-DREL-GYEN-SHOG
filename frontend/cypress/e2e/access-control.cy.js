// Route protection done by frontend/proxy.ts.
describe('Access control', () => {
  let data

  before(() => {
    cy.fixture('testData').then((d) => { data = d })
  })

  it('sends a logged-out user to the login page, remembering where they wanted to go', () => {
    cy.clearCookies()
    cy.visit('/student/dashboard')

    cy.location('pathname').should('eq', '/login')
    cy.location('search').should('eq', '?returnTo=%2Fstudent%2Fdashboard')
    cy.get('[data-cy=auth-submit]').should('be.visible')
    cy.screenshot('access-logged-out-redirect')
  })

  it('does not let a student open an organizer page', () => {
    cy.login(data.student.email, data.student.password)
    cy.visit('/organizer/events')

    cy.location('pathname').should('eq', '/student/dashboard')
    cy.location('search').should('eq', '?organizerAccess=required')
    cy.get('[data-cy=organizer-access-notice]').should('contain.text', data.messages.organizerApproval)
    cy.screenshot('access-student-blocked-organizer')
  })

  it('does not let a student open an admin page', () => {
    cy.login(data.student.email, data.student.password)
    cy.visit('/admin/organizers')

    cy.location('pathname').should('eq', '/student/dashboard')
    cy.get('[data-cy=page-title]').should('contain.text', data.messages.dashboardTitle)
    cy.screenshot('access-student-blocked-admin')
  })
})
