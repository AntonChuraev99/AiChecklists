import { expect, test } from '@playwright/test';
import { DEFAULT_MOCK_NOW } from '../src/data/mock/seed';

// Smoke for the 3.3 scaffold: one placeholder route in every matrix cell, plus the routing
// contracts that a screenshot cannot show (run once, in the 1280-light cell).

test('inbox placeholder renders in the shell', async ({ page }) => {
  // The mock seeds its dates from the browser clock; pin it so sections and labels are stable.
  await page.clock.setFixedTime(DEFAULT_MOCK_NOW);
  await page.goto('/inbox');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(page.getByRole('navigation')).toBeVisible();
  await expect(page).toHaveScreenshot('inbox.png');
});

test.describe('routing contracts', () => {
  test.beforeEach(({}, testInfo) => {
    test.skip(testInfo.project.name !== '1280-light', 'behaviour, not layout: one cell is enough');
  });

  // DESIGN_SPEC §1: `?use=1` creates the list right away, so the template URL is only passed through.
  test('legacy gallery link creates the list from the template, exactly once', async ({ page }) => {
    const visited: string[] = [];
    page.on('framenavigated', (frame) => {
      const url = new URL(frame.url());
      visited.push(url.pathname + url.search);
    });
    await page.goto('/?g=create&template=business-trip-checklist&utm_source=gallery&utm_term=123&ref=x');
    const main = page.getByRole('main');
    const lists = main.getByRole('link', { name: /Business Trip Checklist/ });

    await test.step('lands on the new list with the template name and items', async () => {
      await expect(page).toHaveURL(/\/p\/[^/?]+$/);
      await expect(page.getByRole('heading', { level: 1, name: 'Business Trip Checklist' })).toBeVisible();
      for (const item of ['Passport', 'Boarding pass', 'Hotel confirmation', 'Laptop and charger', 'Travel adapter']) {
        await expect(main.getByText(item, { exact: true })).toBeVisible();
      }
    });

    await test.step('the redirect kept the utm params and dropped the unknown one', async () => {
      expect(visited).toContain('/templates/business-trip-checklist?use=1&utm_source=gallery&utm_term=123');
    });

    await test.step('one list exists, and Back does not create a second', async () => {
      // In-app navigation only: the mock store lives in memory and a full load would reset it.
      await page.getByRole('link', { name: 'Projects', exact: true }).first().click();
      await expect(page).toHaveURL('/projects');
      await expect(lists).toHaveCount(1);
      await page.goBack();
      await page.goBack();
      await expect(page).toHaveURL('/templates/business-trip-checklist');
      await page.getByRole('link', { name: 'Projects', exact: true }).first().click();
      await expect(lists).toHaveCount(1);
    });

    await test.step('a reload does not create it again', async () => {
      await page.goBack();
      await expect(page).toHaveURL('/templates/business-trip-checklist');
      await page.reload();
      await expect(page.getByRole('heading', { level: 1, name: 'Business Trip Checklist' })).toBeVisible();
      // A re-run of the auto-create would leave this URL; the fresh mock store must stay without the list.
      await page.getByRole('link', { name: 'Projects', exact: true }).first().click();
      await expect(page).toHaveURL('/projects');
      await expect(lists).toHaveCount(0);
    });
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
