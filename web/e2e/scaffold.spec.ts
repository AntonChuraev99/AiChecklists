import { expect, test } from '@playwright/test';

// Smoke for the 3.3 scaffold: one placeholder route in every matrix cell, plus the routing
// contracts that a screenshot cannot show (run once, in the 1280-light cell).

test('inbox placeholder renders in the shell', async ({ page }) => {
  await page.goto('/inbox');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(page.getByRole('navigation')).toBeVisible();
  await expect(page).toHaveScreenshot('inbox.png');
});

test.describe('routing contracts', () => {
  test.beforeEach(({}, testInfo) => {
    test.skip(testInfo.project.name !== '1280-light', 'behaviour, not layout: one cell is enough');
  });

  test('legacy gallery link lands on the template with use=1 and the utm params', async ({ page }) => {
    await page.goto('/?g=create&template=business-trip-checklist&utm_source=gallery&utm_term=123&ref=x');
    await expect(page).toHaveURL('/templates/business-trip-checklist?use=1&utm_source=gallery&utm_term=123');
    await expect(page.getByText('business-trip-checklist', { exact: true })).toBeVisible();
  });

  test('a cold /create load opens the dialog over Inbox and keeps the masked URL', async ({ page }) => {
    await page.goto('/create?source=link');
    const dialog = page.getByRole('dialog');
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL('/create?source=link');
    await expect(page).toHaveScreenshot('create-dialog.png');
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(page).toHaveURL('/inbox');
  });

  test('an unknown route shows the not-found page', async ({ page }) => {
    await page.goto('/no/such/page');
    await expect(page.getByRole('link', { name: 'Go to Inbox' })).toBeVisible();
  });

  test('the error scenario reaches the UI through onError', async ({ page }) => {
    await page.goto('/p/2?mock=error');
    // 3.4: a storage failure is no longer shown as "not found" — it gets the load-error notice + Retry.
    await expect(page.getByRole('main').getByRole('alert')).toContainText("Couldn't load your checklists");
  });
});
