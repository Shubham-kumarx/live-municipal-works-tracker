import { expect, test } from '@playwright/test'

for (const [role, heading, link] of [
  ['CITIZEN', 'My Complaints', 'My Complaints'],
  ['ADMIN', 'Complaint management', 'Complaints'],
]) {
  test(`${role} opens the right complaint page immediately after sign-in`, async ({ page }) => {
    const email = process.env[`E2E_${role}_EMAIL`]
    const password = process.env[`E2E_${role}_PASSWORD`]
    if (!email || !password) throw new Error(`E2E_${role}_EMAIL and E2E_${role}_PASSWORD are required`)
    await page.goto('/login')
    await page.locator('input[type="email"]').fill(email)
    await page.getByPlaceholder('Enter your password').fill(password)
    await page.getByRole('button', { name: 'Sign in' }).click()
    const complaintsResponse = page.waitForResponse(response => response.url().endsWith(role === 'CITIZEN' ? '/api/complaints/my' : '/api/complaints'))
    await page.getByRole('link', { name: link, exact: true }).click()
    expect((await complaintsResponse).status()).toBe(200)
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible()
    await expect(page.getByText('Access denied', { exact: true })).toHaveCount(0)
  })
}
