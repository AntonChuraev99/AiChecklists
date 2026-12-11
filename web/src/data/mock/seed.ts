// Deterministic seed for the mock store. EN content, every instant relative to the injected clock,
// so a fixed clock gives byte-identical screens (screenshot baselines depend on it).
//
// Fragile data from DESIGN_SPEC §12 is built in on purpose: a 60-character task title, the longest
// template title, a project with 0 tasks, 3 of 3 attachments, a 6-chip chat reply.

import type { AttachmentDto, LimitsDto, SettingsDto } from '../contract';
import type { MockChecklist, MockFillItem, MockState } from './model';

const HOUR = 3_600_000;
const DAY = 24 * HOUR;

/** 2026-11-18 09:00 UTC — the default fixed clock for tests and screenshots. */
export const DEFAULT_MOCK_NOW = Date.UTC(2026, 10, 18, 9, 0, 0);

/** Remote Config defaults (RemoteConfigKeys.kt) — the mock must not invent other numbers. */
export const DEFAULT_LIMITS: LimitsDto = {
  maxChecklistsFree: 5,
  maxFillsPerChecklistFree: 5,
  maxRecurringRemindersFree: 10,
  maxWeeklyChecklistsFree: 1,
  maxAttachmentsPerItemFree: 3,
  maxItemsPerChecklist: 100,
  aiDailyLimitFree: 10,
  creditCost: { createFromSource: 20, chatClassify: 1, chatAgentTurn: 3 },
  // Credits config defaults (remote_config/current, ADR telegram-stars): 100 start credits,
  // Premium refills to 300, 100 Stars for 30 days.
  freeStartCredits: 100,
  premiumDailyCreditsCap: 300,
  telegramPremiumPriceStars: 100,
};

export const DEFAULT_SETTINGS: SettingsDto = {
  theme: 'System',
  language: 'system',
  keyboardShortcuts: true,
  inboxDisplay: { sort: 'MANUAL', showCompleted: true, groupByDate: true },
};

function item(id: string, text: string, extra: Partial<MockFillItem> = {}): MockFillItem {
  return {
    id,
    text,
    checked: false,
    note: null,
    priority: 0,
    weekday: null,
    reminderAt: null,
    repeatRule: null,
    repeatNextAt: null,
    attachments: [],
    templateItemId: null,
    folderId: null,
    ...extra,
  };
}

function attachment(id: string, fileName: string, now: number): AttachmentDto {
  return {
    id,
    fileName,
    mimeType: 'image/jpeg',
    sizeBytes: 182_000,
    createdAt: now - 2 * DAY,
    width: 1200,
    height: 900,
    previewUrl: null,
    isImage: true,
  };
}

function checklist(id: number, name: string, position: number, now: number, extra: Partial<MockChecklist>): MockChecklist {
  return {
    id,
    name,
    isInbox: false,
    position,
    viewMode: 'Standard',
    foldersEnabled: false,
    separateCompleted: true,
    autoDeleteCompleted: false,
    reminderAt: null,
    repeatRule: null,
    repeatNextAt: null,
    updatedAt: now - position * HOUR,
    folders: [],
    fills: [],
    ...extra,
  };
}

export function seedChecklists(now: number): MockChecklist[] {
  const inbox = checklist(1, 'Inbox', 0, now, {
    isInbox: true,
    fills: [
      {
        id: 101,
        name: 'Inbox',
        isDefault: true,
        createdAt: now - 30 * DAY,
        items: [
          item('in-1', 'Renew passport', { reminderAt: now - DAY + 2 * HOUR, priority: 1 }),
          item('in-2', 'Call the bank about the card', { reminderAt: now + 6 * HOUR }),
          item('in-3', 'Compare three quotes for the kitchen renovation before Friday', {
            reminderAt: now + 2 * DAY,
            note: 'Ask about the warranty and the delivery date.',
          }),
          item('in-4', 'Water the plants', {
            repeatRule: { type: 'DAILY', interval: 3, weekDays: null, endCondition: { kind: 'never' }, resetChecks: true },
            repeatNextAt: now + 3 * DAY,
          }),
          item('in-5', 'Pick up dry cleaning'),
          item('in-6', 'Buy a birthday gift for Sam', { note: 'Something for the garden?' }),
          item('in-7', 'Reply to the landlord', { checked: true }),
        ],
      },
    ],
  });

  const trip = checklist(2, 'Business Trip', 1, now, {
    foldersEnabled: true,
    folders: [
      { id: 'f-docs', text: 'Documents' },
      { id: 'f-tech', text: 'Tech' },
      { id: 'f-clothes', text: 'Clothes' },
    ],
    fills: [
      {
        id: 201,
        name: 'Business Trip',
        isDefault: true,
        createdAt: now - 20 * DAY,
        items: [
          item('bt-1', 'Passport', { folderId: 'f-docs', checked: true }),
          item('bt-2', 'Boarding pass', { folderId: 'f-docs', reminderAt: now + DAY }),
          item('bt-3', 'Hotel confirmation', {
            folderId: 'f-docs',
            attachments: [attachment('a1', 'hotel.jpg', now), attachment('a2', 'map.jpg', now), attachment('a3', 'invoice.jpg', now)],
          }),
          item('bt-4', 'Laptop and charger', { folderId: 'f-tech', priority: 1 }),
          item('bt-5', 'Travel adapter', { folderId: 'f-tech', checked: true }),
          item('bt-6', 'Noise-cancelling headphones', { folderId: 'f-tech' }),
          item('bt-7', 'Two shirts', { folderId: 'f-clothes' }),
          item('bt-8', 'Blazer', { folderId: 'f-clothes', checked: true }),
          item('bt-9', 'Comfortable shoes', { folderId: 'f-clothes' }),
        ],
      },
      {
        id: 202,
        name: 'Delhi · Nov 11',
        isDefault: false,
        createdAt: now - 7 * DAY,
        items: [
          item('bt2-1', 'Passport', { folderId: 'f-docs', checked: true }),
          item('bt2-2', 'Boarding pass', { folderId: 'f-docs', checked: true }),
          item('bt2-3', 'Laptop and charger', { folderId: 'f-tech' }),
        ],
      },
    ],
  });

  const groceries = checklist(3, 'Weekly groceries', 2, now, {
    fills: [
      {
        id: 301,
        name: 'Weekly groceries',
        isDefault: true,
        createdAt: now - 10 * DAY,
        items: [
          item('gr-1', 'Oat milk'),
          item('gr-2', 'Eggs', { checked: true }),
          item('gr-3', 'Spinach'),
          item('gr-4', 'Coffee beans', { priority: 1, reminderAt: now + 4 * HOUR }),
        ],
      },
    ],
  });

  const move = checklist(4, 'Move to the new flat', 3, now, {
    fills: [
      {
        id: 401,
        name: 'Move to the new flat',
        isDefault: true,
        createdAt: now - 5 * DAY,
        items: [item('mv-1', 'Book the movers', { reminderAt: now - 3 * HOUR }), item('mv-2', 'Change the address at the bank')],
      },
    ],
  });

  const reading = checklist(5, 'Reading list', 4, now, {
    fills: [{ id: 501, name: 'Reading list', isDefault: true, createdAt: now - DAY, items: [] }],
  });

  return [inbox, trip, groceries, move, reading];
}

export function seedState(now: number): MockState {
  return {
    session: {
      userId: 'mock-user',
      kind: 'google',
      googleEmail: 'alex@example.com',
      googleDisplayName: 'Alex Morgan',
      googlePhotoUrl: null,
      isPremium: false,
      aiCredits: 80,
      isOnboardingPassed: true,
    },
    limits: DEFAULT_LIMITS,
    telegram: { linked: false, username: null },
    online: true,
    pendingWrites: 0,
    checklists: seedChecklists(now),
    categories: [
      { id: 'travel', name: 'Travel & Packing', templateIds: ['business-trip-checklist', 'weekend-getaway-packing-list'] },
      { id: 'work', name: 'Work & Career', templateIds: ['new-employee-onboarding-checklist'] },
      { id: 'home', name: 'Home & Moving', templateIds: ['moving-house-checklist', 'spring-cleaning-checklist'] },
    ],
    templates: [
      {
        id: 'business-trip-checklist',
        name: 'Business Trip Checklist',
        description: 'Documents, tech and clothes for a short work trip.',
        icon: 'luggage',
        category: 'travel',
        items: ['Passport', 'Boarding pass', 'Hotel confirmation', 'Laptop and charger', 'Travel adapter'],
      },
      {
        id: 'weekend-getaway-packing-list',
        name: 'Weekend Getaway Packing List',
        description: 'Pack light for two nights away.',
        icon: 'backpack',
        category: 'travel',
        items: ['Toiletries', 'Phone charger', 'Swimwear', 'Book'],
      },
      {
        id: 'new-employee-onboarding-checklist',
        name: 'New Employee Onboarding Checklist',
        description: 'Everything a new hire needs in the first two weeks.',
        icon: 'badge',
        category: 'work',
        items: ['Laptop set up', 'Accounts created', 'Meet the team', 'First-week goals agreed'],
      },
      {
        id: 'moving-house-checklist',
        name: 'Moving House Checklist',
        description: 'From boxes to the new address.',
        icon: 'home',
        category: 'home',
        items: ['Book movers', 'Pack the kitchen', 'Update the address', 'Read the meters'],
      },
      {
        id: 'spring-cleaning-checklist',
        name: 'Spring Cleaning Checklist',
        description: 'Room by room, top to bottom.',
        icon: 'cleaning',
        category: 'home',
        items: ['Windows', 'Fridge', 'Wardrobe', 'Balcony'],
      },
    ],
    chat: [
      {
        id: 'm-1',
        role: 'USER',
        content: 'Make a packing list for a 3-day trip to Delhi',
        timestamp: now - 10 * 60_000,
        costCredits: 0,
        linkedChecklistId: null,
        attachments: [],
        choice: null,
        retryText: null,
        paywallCtaCredits: null,
        feedback: null,
      },
      {
        id: 'm-2',
        role: 'ASSISTANT',
        content: 'Here is a packing list for three days in Delhi.',
        timestamp: now - 9 * 60_000,
        costCredits: 3,
        linkedChecklistId: null,
        attachments: [],
        choice: {
          prompt: 'Create this checklist?',
          kind: 'CreateChecklist',
          objectRows: [
            { kind: 'Name', emphasis: 'Primary', value: 'Delhi trip' },
            { kind: 'Preview', emphasis: 'Detail', value: 'Passport and visa' },
            { kind: 'Preview', emphasis: 'Detail', value: 'Light cotton clothes' },
            { kind: 'Preview', emphasis: 'Detail', value: 'Sunscreen' },
            { kind: 'Overflow', emphasis: 'Detail', value: '', count: 9 },
          ],
          options: [
            { id: 'create', label: 'Create checklist', meta: null, role: 'Primary', seedId: null },
            { id: 'inbox', label: 'Add to Inbox instead', meta: null, role: 'Default', seedId: 101 },
            { id: 'trip', label: 'Add to Business Trip', meta: '9', role: 'Default', seedId: 201 },
            { id: 'edit', label: 'Edit list', meta: null, role: 'Default', seedId: null },
            { id: 'shorter', label: 'Make it shorter', meta: null, role: 'Add', seedId: null },
            { id: 'weekly', label: 'Plan it across the week', meta: null, role: 'Add', seedId: null },
          ],
          escape: { id: 'cancel', label: 'Cancel', meta: null, role: 'Escape', seedId: null },
          showMemoryToggle: false,
          rememberChoice: false,
        },
        retryText: null,
        paywallCtaCredits: null,
        feedback: null,
      },
    ],
    updates: [
      {
        version: '1.24',
        unread: true,
        posts: [
          {
            id: 'u-124-onboarding',
            version: '1.24',
            title: 'A quicker start',
            description: 'Try Gisti on a sample note before your first real checklist.',
            publishedAtMillis: now - 2 * DAY,
            iconName: 'sparkle',
            actions: [{ label: 'Open AI Chat', deepLink: 'gisti://ai_chat' }],
          },
        ],
      },
      {
        version: '1.23',
        unread: false,
        posts: [
          {
            id: 'u-123-voice',
            version: '1.23',
            title: 'Talk to Gisti',
            description: 'Start a voice call from the chat and plan out loud.',
            publishedAtMillis: now - 9 * DAY,
            iconName: 'mic',
            actions: [],
          },
        ],
      },
    ],
    settings: DEFAULT_SETTINGS,
  };
}
