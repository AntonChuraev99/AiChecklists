// Gisti's own icon set. Rules (docs/designs/web-react-2026-11-04/REFRESH_2026-12-24.md):
//  - 20 grid, live area 2.5–17.5, round ends, container corners of radius 3 like the app's cards;
//  - the line is set in CSS pixels per size step, so 13 px meta icons are as crisp as 22 px ones;
//  - closed shapes: only an arrow that leaves its box (share, external) may open the contour;
//  - one meaning, one icon. No sparkles: the assistant is a conversation, credits are coins.
// Decorative by default: the control that holds an icon carries the accessible name.
import type { ReactNode } from 'react';

interface IconProps {
  size?: number;
  className?: string;
}

/** Line weight in CSS px. It follows the size in steps, not in proportion. */
function linePx(size: number): number {
  if (size <= 14) return 1.3;
  if (size <= 16) return 1.4;
  if (size <= 22) return 1.6;
  if (size <= 28) return 1.9;
  return 2.2;
}

function icon(paths: ReactNode, { size = 20, className }: IconProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 20 20"
      fill="none"
      stroke="currentColor"
      strokeWidth={(linePx(size) * 20) / size}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className={className}
    >
      {paths}
    </svg>
  );
}

const FOLDER =
  'M3.25 6.5a2.5 2.5 0 0 1 2.5-2.5h1.9c.7 0 1.3.3 1.8.8l.7.8c.3.4.8.6 1.3.6h2.8a2.5 2.5 0 0 1 2.5 2.5v5a2.5 2.5 0 0 1-2.5 2.5h-8.5a2.5 2.5 0 0 1-2.5-2.5z';
const PAGE = 'M11.4 3H7.25a2.75 2.75 0 0 0-2.75 2.75v8.5A2.75 2.75 0 0 0 7.25 17h5.5a2.75 2.75 0 0 0 2.75-2.75V7.1z';
const PAGE_FOLD = 'M11.4 3v2.4a1.7 1.7 0 0 0 1.7 1.7h2.4';
const STAR = 'M10 3l2.1 4.3 4.7.7-3.4 3.3.8 4.7-4.2-2.2L5.8 16l.8-4.7L3.2 8l4.7-.7z';

// Navigation
export const InboxIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="3.5" width="13.5" height="13" rx="3" />
      <path d="M3.25 11h3.1c.5 0 .9.3 1.1.7l.3.6c.2.4.6.7 1.1.7h2.3c.5 0 .9-.3 1.1-.7l.3-.6c.2-.4.6-.7 1.1-.7h3.1" />
    </>,
    p,
  );
/** Shows the current day of the month. */
export const TodayIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="3.5" width="13.5" height="13" rx="3" />
      <text x="10" y="13.1" textAnchor="middle" fontSize="8.6" fontWeight="700" letterSpacing="-0.3" fill="currentColor" stroke="none">
        {new Date().getDate()}
      </text>
    </>,
    p,
  );
export const CalendarIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="4.25" width="13.5" height="12.25" rx="3" />
      <path d="M3.25 8.25h13.5M7 2.75v2.6M13 2.75v2.6" />
      <path d="M7 12.3h.01M10 12.3h.01M13 12.3h.01" strokeWidth="1.9" />
    </>,
    p,
  );
export const TemplatesIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="6.25" width="13.5" height="10.5" rx="3" />
      <path d="M5.75 3.25h8.5M7 10h6M7 13h3.5" />
    </>,
    p,
  );
export const FolderIcon = (p: IconProps) => icon(<path d={FOLDER} />, p);
export const OverviewIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M8 5.5h8.5M8 10h8.5M8 14.5h8.5" />
      <path d="M4 5.5h.01M4 10h.01M4 14.5h.01" strokeWidth="2.2" />
    </>,
    p,
  );
export const UpdatesIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M15.75 4.2v10.6L8.5 12.4H5.25A2.25 2.25 0 0 1 3 10.15v-1.3A2.25 2.25 0 0 1 5.25 6.6H8.5z" />
      <path d="M5.75 12.4v2.35a1.75 1.75 0 0 0 3.5 0v-2.1" />
    </>,
    p,
  );
export const SettingsIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M8.75 3.2a2.5 2.5 0 0 1 2.5 0l3.6 2.1a2.5 2.5 0 0 1 1.25 2.15v5.1a2.5 2.5 0 0 1-1.25 2.15l-3.6 2.1a2.5 2.5 0 0 1-2.5 0l-3.6-2.1a2.5 2.5 0 0 1-1.25-2.15v-5.1A2.5 2.5 0 0 1 5.15 5.3z" />
      <circle cx="10" cy="10" r="2.35" />
    </>,
    p,
  );

// Assistant
/** The assistant: a conversation that ends in a done list. */
export const ChatIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M6.25 3.25h7.5a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3H10l-3.5 2.9v-2.9h-.25a3 3 0 0 1-3-3v-5a3 3 0 0 1 3-3z" />
      <path d="M7.2 8.9l2 2 3.7-4" />
    </>,
    p,
  );
/** AI credits: two coins, the back one passing behind. */
export const CreditsIcon = (p: IconProps) =>
  icon(
    <>
      <circle cx="7.75" cy="8" r="4.5" />
      <path d="M12.22 7.5A4.5 4.5 0 1 1 7.78 12.5" />
    </>,
    p,
  );
/** A new checklist made from something: a page with a plus. */
export const CreateIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="3.25" width="13.5" height="13.5" rx="3" />
      <path d="M10 6.9v6.2M6.9 10h6.2" />
    </>,
    p,
  );
export const SendIcon = (p: IconProps) => icon(<path d="M10 16V4.4M5 9.2l5-5 5 5" />, p);

// Controls
export const DisplayIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M3.25 6.75H9.5M13.7 6.75h3.05M3.25 13.25H6.3M10.5 13.25h6.25" />
      <circle cx="11.6" cy="6.75" r="2.1" />
      <circle cx="8.4" cy="13.25" r="2.1" />
    </>,
    p,
  );
export const SearchIcon = (p: IconProps) =>
  icon(
    <>
      <circle cx="9" cy="9" r="5.5" />
      <path d="M13 13l3.6 3.6" />
    </>,
    p,
  );
export const PlusIcon = (p: IconProps) => icon(<path d="M10 4v12M4 10h12" />, p);
export const CloseIcon = (p: IconProps) => icon(<path d="M5 5l10 10M15 5L5 15" />, p);
export const ChevronDownIcon = (p: IconProps) => icon(<path d="M5.5 8l4.5 4.5L14.5 8" />, p);
export const ChevronRightIcon = (p: IconProps) => icon(<path d="M8 5.5l4.5 4.5L8 14.5" />, p);
export const CheckIcon = (p: IconProps) => icon(<path d="M4 10.6l3.9 3.9L16 5.9" />, p);
export const MoreIcon = (p: IconProps) => icon(<path d="M4.5 10h.01M10 10h.01M15.5 10h.01" strokeWidth="2.6" />, p);
export const ShareIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M7 8.2h-.5A2.5 2.5 0 0 0 4 10.7v3.8A2.5 2.5 0 0 0 6.5 17h7a2.5 2.5 0 0 0 2.5-2.5v-3.8a2.5 2.5 0 0 0-2.5-2.5H13" />
      <path d="M10 12V3.1M7.1 5.8L10 2.9l2.9 2.9" />
    </>,
    p,
  );
export const ExternalIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M9 4.5H6.5A2.5 2.5 0 0 0 4 7v6.5A2.5 2.5 0 0 0 6.5 16H13a2.5 2.5 0 0 0 2.5-2.5V11" />
      <path d="M9.6 10.4l7-7M12.4 3.2h4.4v4.4" />
    </>,
    p,
  );
export const TrashIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M3.5 5.6h13M7.6 5.6v-1A1.6 1.6 0 0 1 9.2 3h1.6a1.6 1.6 0 0 1 1.6 1.6v1" />
      <path d="M5.1 5.6l.6 8.8A2.6 2.6 0 0 0 8.3 17h3.4a2.6 2.6 0 0 0 2.6-2.6l.6-8.8" />
    </>,
    p,
  );

const THUMB =
  'M6.5 8.9l2.7-5.2c.2-.3.5-.5.8-.45 1.1.15 1.8 1.1 1.65 2.2l-.35 2.55h3.45a1.9 1.9 0 0 1 1.87 2.25l-.87 4.7a1.9 1.9 0 0 1-1.87 1.55H6.5z';
const thumb = (up: boolean, { filled = false, ...p }: IconProps & { filled?: boolean }) =>
  icon(
    <g transform={up ? undefined : 'rotate(180 10 10)'}>
      <path d={THUMB} fill={filled ? 'currentColor' : 'none'} />
      <path d="M3.4 8.9v7.6" />
    </g>,
    p,
  );
export const ThumbUpIcon = (p: IconProps & { filled?: boolean }) => thumb(true, p);
export const ThumbDownIcon = (p: IconProps & { filled?: boolean }) => thumb(false, p);

// Task attributes
export const BellIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M10 3.1a4.6 4.6 0 0 0-4.6 4.6v2.4c0 .6-.2 1.2-.6 1.7l-.7 1c-.3.5 0 1.1.6 1.1h10.6c.6 0 .9-.6.6-1.1l-.7-1c-.4-.5-.6-1.1-.6-1.7V7.7A4.6 4.6 0 0 0 10 3.1z" />
      <path d="M8.2 16.7a2.6 2.6 0 0 0 3.6 0" />
    </>,
    p,
  );
export const RepeatIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M3.75 9.2v-.7a3 3 0 0 1 3-3h9.5M13.8 3l2.5 2.5L13.8 8" />
      <path d="M16.25 10.8v.7a3 3 0 0 1-3 3h-9.5M6.2 17l-2.5-2.5L6.2 12" />
    </>,
    p,
  );
export const StarIcon = ({ filled = true, ...p }: IconProps & { filled?: boolean }) =>
  icon(<path d={STAR} fill={filled ? 'currentColor' : 'none'} />, p);
export const NoteIcon = (p: IconProps) => icon(<path d="M4 5.75h12M4 10h12M4 14.25h6.5" />, p);
export const PaperclipIcon = (p: IconProps) =>
  icon(<path d="M16.9 9.2l-6.6 6.6a4.2 4.2 0 0 1-5.95-5.95l6.75-6.75a2.8 2.8 0 0 1 3.97 3.97l-6.6 6.6a1.4 1.4 0 0 1-1.98-1.98l4.9-4.9" />, p);

// Sources and files
export const FileIcon = (p: IconProps) =>
  icon(
    <>
      <path d={PAGE} />
      <path d={PAGE_FOLD} />
      <path d="M7.6 10.6h4.8M7.6 13.5h2.9" />
    </>,
    p,
  );
/** A page with a format label, so PDF and plain file do not share one picture. */
export const PdfIcon = (p: IconProps) =>
  icon(
    <>
      <path d={PAGE} />
      <path d={PAGE_FOLD} />
      <rect x="7" y="10" width="6" height="4" rx="1" fill="currentColor" stroke="none" />
    </>,
    p,
  );
export const ImageIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="3.25" y="3.5" width="13.5" height="13" rx="3" />
      <circle cx="7.4" cy="7.6" r="1.35" />
      <path d="M3.6 14.6l2.7-2.5c.5-.5 1.2-.5 1.7 0l1.3 1.2 2.7-3c.5-.5 1.3-.5 1.8 0l2.9 3.1" />
    </>,
    p,
  );
export const LinkIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M8.4 11.6a3.1 3.1 0 0 0 4.4 0l2.7-2.7a3.1 3.1 0 0 0-4.4-4.4l-1 1" />
      <path d="M11.6 8.4a3.1 3.1 0 0 0-4.4 0l-2.7 2.7a3.1 3.1 0 0 0 4.4 4.4l1-1" />
    </>,
    p,
  );
export const TextIcon = (p: IconProps) => icon(<path d="M4 6.6V4.4h12v2.2M10 4.4v11.8M7.6 16.2h4.8" />, p);
export const MicIcon = (p: IconProps) =>
  icon(
    <>
      <rect x="7.25" y="2.75" width="5.5" height="9" rx="2.75" />
      <path d="M4.5 9.4a5.5 5.5 0 0 0 11 0M10 14.9v2.4" />
    </>,
    p,
  );

// Status
/** Not synced: a cloud with a cross. */
export const OfflineIcon = (p: IconProps) =>
  icon(
    <>
      <path d="M6 15.75a3.6 3.6 0 0 1-.6-7.15 4.75 4.75 0 0 1 9.2 1.05A3.1 3.1 0 0 1 14 15.75z" />
      <path d="M8.5 10l3 3M11.5 10l-3 3" />
    </>,
    p,
  );
export const AlertIcon = (p: IconProps) =>
  icon(
    <>
      <circle cx="10" cy="10" r="7" />
      <path d="M10 6.4v4.2" />
      <path d="M10 13.5h.01" strokeWidth="2" />
    </>,
    p,
  );
