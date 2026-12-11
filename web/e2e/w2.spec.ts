import { expect, test, type Page } from '@playwright/test';
import { DEFAULT_MOCK_NOW } from '../src/data/mock/seed';

// Step 3.4 W2 screens on the mock store: chat, ⌘K, Today, Calendar, Projects, Templates, Updates,
// Settings, Sign in, Upgrade. Matrix: 1440 / 1024 / 768 / 390 in light and dark; chat and Upgrade
// also in Hindi and at 200% zoom.

const CELLS = ['1440-light', '1440-dark', '1024-light', '1024-dark', '768-light', '768-dark', '390-light', '390-dark'];
const EXTRA = ['hi-1440-light', 'hi-390-dark', 'zoom200-1280-light'];
const STATE_CELLS = ['1440-light', '390-dark'];

async function open(page: Page, url: string) {
  await page.clock.setFixedTime(DEFAULT_MOCK_NOW);
  await page.goto(url);
}

function only(cells: string[]) {
  test.beforeEach(({}, info) => {
    test.skip(!cells.includes(info.project.name), 'W2 matrix');
  });
}

test.describe('pages', () => {
  only(CELLS);

  const pages: [string, string, RegExp][] = [
    ['today', '/today', /Today/],
    ['calendar-free', '/calendar', /Calendar/],
    ['calendar-week', '/calendar?mock=premium', /Calendar/],
    ['calendar-month', '/calendar?mock=premium&view=month', /Calendar/],
    ['projects', '/projects', /Projects/],
    ['templates', '/templates', /Templates/],
    ['template', '/templates/business-trip-checklist', /Business/],
    ['updates', '/updates', /Updates/],
    ['settings', '/settings', /Settings/],
    ['signin', '/signin?mock=anonymous', /Sign in/],
  ];
  for (const [name, url, heading] of pages) {
    test(name, async ({ page }) => {
      await open(page, url);
      await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible();
      await expect(page).toHaveScreenshot(`w2-${name}.png`, { fullPage: false });
    });
  }

  test('projects list layout', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'two cells');
    await open(page, '/projects');
    await page.getByRole('radio', { name: 'List' }).click();
    await expect(page).toHaveScreenshot('w2-projects-list.png');
  });

  test('today details', async ({ page }, info) => {
    test.skip(!['1440-light', '1024-dark', '390-light'].includes(info.project.name), 'three cells');
    await open(page, '/today');
    await page.locator('[data-task-open]').first().click();
    await expect(page).toHaveURL(/\/today\/t\//);
    await expect(page).toHaveScreenshot('w2-today-details.png');
  });
});

test.describe('chat', () => {
  only([...CELLS, ...EXTRA]);

  test('thread with a choice card', async ({ page }) => {
    await open(page, '/chat');
    await expect(page.getByRole('button', { name: 'Create checklist' })).toBeVisible();
    await expect(page).toHaveScreenshot('w2-chat.png');
  });

  test('out of credits (Free)', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name) && info.project.name !== 'zoom200-1280-light', 'state cells');
    await open(page, '/chat?mock=free_limit');
    await expect(page.getByRole('button', { name: 'Get Pro' })).toBeVisible();
    await expect(page).toHaveScreenshot('w2-chat-credits-free.png');
  });

  test('guest', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'state cells');
    await open(page, '/chat?mock=anonymous');
    await expect(page.getByRole('button', { name: 'Sign in with Google' })).toBeVisible();
    await expect(page).toHaveScreenshot('w2-chat-guest.png');
  });

  test('AI error with Retry', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'state cells');
    await open(page, '/chat?mock_chat=timeout');
    const input = page.getByRole('textbox', { name: 'Message Gisti' }).or(page.getByRole('textbox').last());
    await input.first().fill('Plan my Saturday');
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: 'Retry' }).last()).toBeVisible();
    await expect(page).toHaveScreenshot('w2-chat-error.png');
  });

  test('chat docked beside a task: details become a drawer', async ({ page }, info) => {
    test.skip(info.project.name !== '1440-light', 'one cell');
    await open(page, '/inbox/t/in-1');
    await page.getByRole('button', { name: 'Ask Gisti about this task' }).click();
    await expect(page.getByText(/^About: /)).toBeVisible();
    await expect(page).toHaveScreenshot('w2-chat-task-context.png');
  });

  // ChatSessionController states (3.2d): batch plan, which-list + memory, inline edit, executing, in flight.
  const states: [string, string, (page: Page) => Promise<void>][] = [
    ['batch', 'batch', async (page) => void (await expect(page.getByRole('button', { name: 'Do it all' })).toBeVisible())],
    ['which-list', 'which_list', async (page) => void (await expect(page.getByRole('checkbox', { name: 'Remember my choice' })).toBeVisible())],
    ['editing', 'editing', async (page) => void (await expect(page.getByRole('button', { name: 'Save' })).toBeVisible())],
    ['executing', 'executing', async (page) => void (await expect(page.getByRole('button', { name: /Creating/ })).toBeVisible())],
    ['processing', 'processing', async (page) => void (await expect(page.getByRole('button', { name: 'Stop' })).toBeVisible())],
  ];
  for (const [name, state, ready] of states) {
    test(`session state: ${name}`, async ({ page }, info) => {
      test.skip(!STATE_CELLS.includes(info.project.name) && !(name === 'batch' && EXTRA.includes(info.project.name)), 'state cells');
      await open(page, `/chat?mock_chat_state=${state}`);
      await ready(page);
      await expect(page).toHaveScreenshot(`w2-chat-${name}.png`);
    });
  }
});

test.describe('upgrade', () => {
  only([...CELLS, ...EXTRA]);

  test('free', async ({ page }) => {
    await open(page, '/upgrade?upgrade=limit_checklists&mock=free_limit');
    await expect(page.getByRole('dialog')).toBeVisible();
    await expect(page.getByRole('table')).toBeVisible();
    await expect(page).toHaveScreenshot('w2-upgrade-free.png');
  });

  for (const [name, query] of [
    ['signed-out', 'mock=anonymous'],
    ['premium', 'mock=premium'],
    ['config-partial', 'mock=config_partial'],
    ['odd-limits', 'mock=odd_limits'],
  ] as const) {
    test(name, async ({ page }, info) => {
      test.skip(!STATE_CELLS.includes(info.project.name) && !(name === 'signed-out' && info.project.name === 'zoom200-1280-light'), 'state cells');
      await open(page, `/upgrade?${query}`);
      await expect(page.getByRole('dialog')).toBeVisible();
      await expect(page).toHaveScreenshot(`w2-upgrade-${name}.png`);
    });
  }

  test('paid after the plan flips', async ({ page }, info) => {
    test.skip(!STATE_CELLS.includes(info.project.name), 'state cells');
    await open(page, '/upgrade');
    await expect(page.getByRole('heading', { name: 'Choose how to pay' })).toBeVisible();
    await page.evaluate(() => (window as unknown as { __gistiMock: { setPremium(v: boolean): void } }).__gistiMock.setPremium(true));
    await expect(page.getByRole('dialog').getByText('Premium is on').first()).toBeVisible();
    await expect(page).toHaveScreenshot('w2-upgrade-paid.png');
  });
});

test.describe('palette', () => {
  only(['1440-light', '1440-dark', '768-light', '390-light', '390-dark']);

  test('search', async ({ page }) => {
    await open(page, '/inbox');
    // The shell binds its key map in an effect: press only once the page has rendered.
    await expect(page.getByRole('heading', { level: 1, name: 'Inbox' })).toBeVisible();
    await page.keyboard.press('ControlOrMeta+k');
    await page.getByRole('combobox').fill('pa');
    await expect(page.getByRole('option', { name: /Ask Gisti: pa/ })).toBeVisible();
    await expect(page).toHaveScreenshot('w2-palette.png');
  });
});

test.describe('behaviour', () => {
  only(['1440-light']);

  test('send in chat and pick an option', async ({ page }) => {
    await open(page, '/chat');
    const composer = page.getByPlaceholder('Message Gisti').or(page.locator('textarea')).first();
    await composer.fill('Add milk to Inbox');
    await page.keyboard.press('Enter');
    await expect(page.getByText('Noted: Add milk to Inbox')).toBeVisible();
    await page.getByRole('button', { name: 'Create checklist' }).click();
    await expect(page.getByText(/^Done — Create checklist\.$/)).toBeVisible();
    await expect(page.getByRole('button', { name: 'Create checklist' })).toHaveCount(0);
  });

  test('empty send is said, not swallowed', async ({ page }) => {
    await open(page, '/chat');
    await page.getByRole('button', { name: 'Send' }).click();
    await expect(page.getByRole('status').filter({ hasText: /./ }).last()).toBeVisible();
  });

  test('out of credits keeps the text and offers Upgrade', async ({ page }) => {
    await open(page, '/chat?mock=free_limit');
    const composer = page.locator('textarea').first();
    await composer.fill('Plan my week');
    await page.keyboard.press('Enter');
    await expect(composer).toHaveValue('Plan my week');
    await page.getByRole('button', { name: 'Get Pro' }).click();
    await expect(page).toHaveURL(/\/upgrade/);
    await expect(page.getByRole('dialog').getByText("You've used your free AI credits.")).toBeVisible();
  });

  test('batch plan: Do it all executes, Stop drops a waiting plan', async ({ page }) => {
    await open(page, '/chat?mock_chat_state=batch');
    await page.getByRole('button', { name: 'Stop' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'Okay, cancelled.' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Do it all' })).toHaveCount(0);
    await open(page, '/chat?mock_chat_state=batch');
    await page.getByRole('button', { name: 'Do it all' }).click();
    await expect(page.getByText(/^Done — Do it all\.$/)).toBeVisible();
  });

  test('Stop on a turn in flight says the answer still comes', async ({ page }) => {
    await open(page, '/chat?mock_chat_state=processing');
    await page.getByRole('button', { name: 'Stop' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'This answer is already on its way' })).toBeVisible();
  });

  test('which-list remembers the pick only when asked', async ({ page }) => {
    await open(page, '/chat?mock_chat_state=which_list');
    const remember = page.getByRole('checkbox', { name: 'Remember my choice' });
    await expect(remember).not.toBeChecked();
    await remember.check();
    await expect(remember).toBeChecked();
    await page.getByRole('button', { name: /Weekly groceries/ }).click();
    await expect(page.getByText(/by default from now on/)).toBeVisible();
  });

  test('inline edit: blank Save is said, an edit executes', async ({ page }) => {
    await open(page, '/chat');
    await page.getByRole('button', { name: 'Edit list' }).click();
    const field = page.getByRole('textbox', { name: 'Edit' });
    await expect(field).toHaveValue('Delhi trip');
    await expect(field).toBeFocused();
    await field.fill('');
    await page.getByRole('button', { name: 'Save' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'Type something first.' }).first()).toBeVisible();
    await field.fill('Delhi, 4 days');
    await field.press('Enter');
    await expect(page.getByText(/^Done — Create checklist: Delhi, 4 days\.$/)).toBeVisible();
  });

  test('⌘K navigates', async ({ page }) => {
    await open(page, '/inbox');
    // The shell binds its key map in an effect: press only once the page has rendered.
    await expect(page.getByRole('heading', { level: 1, name: 'Inbox' })).toBeVisible();
    await page.keyboard.press('ControlOrMeta+k');
    await page.getByRole('combobox').fill('templ');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/templates$/);
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  test('⌘K Ask Gisti sends the text to the chat', async ({ page }) => {
    await open(page, '/inbox');
    // The shell binds its key map in an effect: press only once the page has rendered.
    await expect(page.getByRole('heading', { level: 1, name: 'Inbox' })).toBeVisible();
    await page.keyboard.press('ControlOrMeta+k');
    await page.getByRole('combobox').fill('what is due today');
    await page.getByRole('option', { name: /Ask Gisti: what is due today/ }).click();
    await expect(page.getByText('Noted: what is due today')).toBeVisible();
  });

  test('Upgrade states: signed out, then signed in Free, then Paid', async ({ page }) => {
    await open(page, '/upgrade?mock=anonymous');
    await expect(page.getByRole('heading', { name: 'Sign in to get Premium' })).toBeVisible();
    await page.getByRole('button', { name: 'Sign in with Google' }).click();
    await expect(page.getByRole('heading', { name: 'Choose how to pay' })).toBeVisible();
    const tg = page.getByRole('link', { name: 'Pay with Telegram Stars (opens Telegram)' });
    await expect(tg).toHaveAttribute('href', /^https:\/\/t\.me\/gisti_app_bot/);
    const play = page.getByRole('link', { name: /Get it on Google Play/ });
    await expect(play).toHaveAttribute('href', /utm_campaign%3Ddirect/);
    await page.evaluate(() => (window as unknown as { __gistiMock: { setPremium(v: boolean): void } }).__gistiMock.setPremium(true));
    await expect(page.getByRole('heading', { name: 'Welcome to Premium' })).toBeVisible();
  });

  test('Upgrade for a Premium user manages instead of selling', async ({ page }) => {
    await open(page, '/upgrade?mock=premium');
    await expect(page.getByRole('heading', { name: 'Gisti Premium' })).toBeVisible();
    await expect(page.getByText('Choose how to pay')).toHaveCount(0);
    await expect(page.getByRole('link', { name: /Google Play subscriptions/ })).toBeVisible();
  });

  test('Already paid? checks the plan and says it is still Free', async ({ page }) => {
    await open(page, '/upgrade');
    await page.getByRole('button', { name: 'Already paid?' }).click();
    await page.getByRole('button', { name: 'Check again' }).click();
    await expect(page.getByText('Still on Free. Check that you paid with this Google account.').first()).toBeVisible();
  });

  test('template ?use=1 creates once and drops the flag', async ({ page }) => {
    await open(page, '/templates/business-trip-checklist?use=1');
    await expect(page).toHaveURL(/\/p\/\d+$/);
  });

  test('Free calendar offers Upgrade with the calendar source', async ({ page }) => {
    await open(page, '/calendar');
    await page.getByRole('button', { name: 'Upgrade to Premium' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
  });
});
