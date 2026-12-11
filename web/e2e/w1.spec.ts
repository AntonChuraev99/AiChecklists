import { expect, test, type Page } from '@playwright/test';
import { DEFAULT_MOCK_NOW } from '../src/data/mock/seed';

// Step 3.4 W1 screens on the mock store: shells, Inbox, Project + details, Create with AI.
// Matrix: 1440 / 1024 / 768 / 390 in light and dark; Inbox also in Hindi and at 200% zoom.

const W1_CELLS = ['1440-light', '1440-dark', '1024-light', '1024-dark', '768-light', '768-dark', '390-light', '390-dark'];
const INBOX_EXTRA = ['hi-1440-light', 'hi-390-dark', 'zoom200-1280-light'];
const STATE_CELLS = ['1440-light', '390-dark'];

async function open(page: Page, url: string) {
  // The mock seeds its dates from the browser clock; pin it so sections and labels are stable.
  await page.clock.setFixedTime(DEFAULT_MOCK_NOW);
  await page.goto(url);
}

test.describe('inbox', () => {
  test.beforeEach(({}, info) => {
    test.skip(![...W1_CELLS, ...INBOX_EXTRA].includes(info.project.name), 'W1 matrix');
  });

  test('sections and rows', async ({ page }) => {
    await open(page, '/inbox');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(page.locator('[data-task-row]').first()).toBeVisible();
    await expect(page).toHaveScreenshot('w1-inbox.png');
  });

  test('details panel', async ({ page }, info) => {
    test.skip(INBOX_EXTRA.includes(info.project.name) && info.project.name !== 'hi-1440-light', 'one Hindi cell');
    await open(page, '/inbox/t/in-1');
    await expect(page.getByRole('textbox', { name: /./ }).first()).toBeVisible();
    await expect(page).toHaveScreenshot('w1-inbox-details.png');
  });
});

test.describe('inbox states', () => {
  test.beforeEach(({}, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'states: two cells');
  });

  for (const scenario of ['empty', 'loading', 'error', 'offline', 'free_limit'] as const) {
    test(scenario, async ({ page }) => {
      await open(page, `/inbox?mock=${scenario}`);
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
      if (scenario === 'error') await expect(page.getByRole('alert').first()).toBeVisible();
      await expect(page).toHaveScreenshot(`w1-inbox-${scenario}.png`);
    });
  }
});

test.describe('project', () => {
  test.beforeEach(({}, info) => {
    test.skip(!W1_CELLS.includes(info.project.name), 'W1 matrix');
  });

  test('folders and completed', async ({ page }) => {
    await open(page, '/p/2');
    await expect(page.getByRole('heading', { level: 1, name: 'Business Trip' })).toBeVisible();
    await expect(page).toHaveScreenshot('w1-project.png');
  });

  test('details with attachments at the free limit', async ({ page }) => {
    await open(page, '/p/2/t/bt-3');
    await expect(page.getByText(/3 of 3/)).toBeVisible();
    await expect(page).toHaveScreenshot('w1-project-details.png');
  });

  test('second fill', async ({ page }) => {
    await open(page, '/p/2/fill/202');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(page).toHaveScreenshot('w1-project-fill.png');
  });
});

test.describe('create with AI', () => {
  test.beforeEach(({}, info) => {
    test.skip(!W1_CELLS.includes(info.project.name), 'W1 matrix');
  });

  test('link source', async ({ page }) => {
    await open(page, '/create?source=link');
    await expect(page.getByRole('dialog')).toBeVisible();
    await expect(page).toHaveScreenshot('w1-create-link.png');
  });

  test('out of credits', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'state: two cells');
    await open(page, '/create?source=photo&mock=free_limit');
    await expect(page.getByRole('dialog')).toBeVisible();
    await expect(page.getByText('Free AI credits used up')).toBeVisible();
    await expect(page).toHaveScreenshot('w1-create-credits.png');
  });

  test('progress', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'state: two cells');
    await open(page, '/create?source=text&mock_latency=60000');
    await page.getByRole('textbox', { name: 'Your text' }).fill('Pack for a 3-day trip to Delhi: passport, charger, shirts');
    await page.getByRole('button', { name: 'Create checklist' }).click();
    await expect(page.getByText('Uploading…')).toBeVisible();
    await expect(page).toHaveScreenshot('w1-create-progress.png');
  });

  test('empty link is named, not sent', async ({ page }, info) => {
    test.skip(info.project.name !== '1440-light', 'behaviour: one cell');
    await open(page, '/create?source=link');
    await page.getByRole('button', { name: 'Create checklist' }).click();
    await expect(page.getByRole('alert')).toHaveText('Enter a URL to analyze');
  });
});

test.describe('compact overview sheet', () => {
  test.beforeEach(({}, info) => {
    test.skip(!['390-light', '390-dark'].includes(info.project.name), 'compact only');
  });

  test('opens the sidebar content', async ({ page }) => {
    await open(page, '/inbox');
    await page.getByRole('button', { name: 'Overview' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await expect(page).toHaveScreenshot('w1-overview-sheet.png');
  });
});

test.describe('behaviour', () => {
  test.beforeEach(({}, info) => {
    test.skip(info.project.name !== '1440-light', 'behaviour: one cell');
  });

  test('check a task, then Undo', async ({ page }) => {
    await open(page, '/inbox');
    const box = page.getByRole('checkbox', { name: 'Pick up dry cleaning' });
    await box.click();
    await expect(box).toBeChecked();
    await page.getByRole('button', { name: 'Undo' }).click();
    await expect(box).not.toBeChecked();
  });

  test('Q focuses quick add, Enter adds, empty submit is said', async ({ page }) => {
    await open(page, '/inbox');
    await page.locator('body').click({ position: { x: 5, y: 300 } });
    await page.keyboard.press('q');
    const input = page.getByRole('textbox', { name: 'Add a task' });
    await expect(input).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.getByText('Type the task first.')).toBeVisible();
    await input.fill('Call the landlord');
    await page.keyboard.press('Enter');
    await expect(page.getByRole('link', { name: /Call the landlord/ })).toBeVisible();
    await expect(input).toBeFocused();
  });

  test('J moves between rows, Escape closes the docked panel', async ({ page }) => {
    await open(page, '/inbox');
    await page.locator('body').click({ position: { x: 5, y: 300 } });
    await page.keyboard.press('j');
    await expect(page.locator('[data-task-open]').first()).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/inbox\/t\//);
    await expect(page.getByRole('complementary', { name: 'Task details' })).toBeVisible();
    await page.getByRole('complementary', { name: 'Task details' }).press('Escape');
    await expect(page).toHaveURL('/inbox');
  });

  test('the free attachment limit is shown with Upgrade', async ({ page }) => {
    await open(page, '/p/2/t/bt-3');
    await expect(page.getByText('The free plan allows 3 attachments per task.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Upgrade to Premium' })).toBeVisible();
  });
});
