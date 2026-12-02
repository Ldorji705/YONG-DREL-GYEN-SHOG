// Cypress configuration for the Yongdrel Gyenshog front end (SWE302 Unit 7.5 / Practical 8).
// Needs the Docker Compose stack (API Gateway on :8080) and the Next.js dev server (npm run dev, :3000).
const { defineConfig } = require('cypress')

module.exports = defineConfig({
  e2e: {
    // Must match APP_ORIGIN exactly: the auth route rejects requests from any other origin.
    baseUrl: 'http://localhost:3000',
    specPattern: 'cypress/e2e/**/*.cy.js',
    supportFile: 'cypress/support/e2e.js',
    viewportWidth: 1280,
    viewportHeight: 800,
    // Pages are rendered on the server and call the microservices, so allow a little more time.
    defaultCommandTimeout: 10000,
    pageLoadTimeout: 60000,
    video: false,
    screenshotOnRunFailure: true,
    screenshotsFolder: 'cypress/screenshots',
  },
})
