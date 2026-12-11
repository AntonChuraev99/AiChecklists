// In-memory shapes of the mock store — close to the Kotlin entities (Checklist / ChecklistFill /
// ChecklistFillItem), flattened where the mock gains nothing from the template/fill split.

import type {
  AttachmentDto,
  ChatMessageDto,
  ChecklistViewMode,
  EpochMs,
  LimitsDto,
  ReminderRepeatRuleDto,
  SessionDto,
  SettingsDto,
  TelegramLinkDto,
  TemplateCategoryDto,
  TemplateDto,
  UpdateGroupDto,
} from '../contract';

export interface MockFillItem {
  id: string;
  text: string;
  checked: boolean;
  note: string | null;
  priority: number;
  weekday: number | null;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  attachments: AttachmentDto[];
  templateItemId: string | null;
  folderId: string | null;
}

export interface MockFill {
  id: number;
  name: string;
  isDefault: boolean;
  createdAt: EpochMs;
  items: MockFillItem[];
}

export interface MockChecklist {
  id: number;
  name: string;
  isInbox: boolean;
  position: number;
  viewMode: ChecklistViewMode;
  foldersEnabled: boolean;
  separateCompleted: boolean;
  autoDeleteCompleted: boolean;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  updatedAt: EpochMs;
  folders: { id: string; text: string }[];
  fills: MockFill[];
}

export interface MockState {
  session: SessionDto;
  limits: LimitsDto;
  telegram: TelegramLinkDto;
  online: boolean;
  pendingWrites: number;
  checklists: MockChecklist[];
  templates: TemplateDto[];
  categories: TemplateCategoryDto[];
  chat: ChatMessageDto[];
  updates: UpdateGroupDto[];
  settings: SettingsDto;
}
