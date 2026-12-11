// Stroke icons drawn on a 24 grid (lucide geometry, as on the canvas boards). Decorative by default:
// the control that holds an icon carries the accessible name.
import type { ReactNode } from 'react';

interface IconProps {
  size?: number;
  className?: string;
  strokeWidth?: number;
}

function stroke(paths: ReactNode, { size = 20, className, strokeWidth = 1.8 }: IconProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className={className}
    >
      {paths}
    </svg>
  );
}

function filled(paths: ReactNode, { size = 20, className }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true" className={className}>
      {paths}
    </svg>
  );
}

export const InboxIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M22 12h-6l-2 3h-4l-2-3H2" />
      <path d="M5.5 5.1 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.5-6.9A2 2 0 0 0 16.8 4H7.2a2 2 0 0 0-1.7 1.1z" />
    </>,
    p,
  );
export const TodayIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="3" y="4" width="18" height="18" rx="2" />
      <path d="M16 2v4M8 2v4M3 10h18M9 16l2 2 4-4" />
    </>,
    p,
  );
export const CalendarIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="3" y="4" width="18" height="18" rx="2" />
      <path d="M16 2v4M8 2v4M3 10h18" />
    </>,
    p,
  );
export const TemplatesIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="3" y="3" width="7" height="9" rx="1" />
      <rect x="14" y="3" width="7" height="5" rx="1" />
      <rect x="14" y="12" width="7" height="9" rx="1" />
      <rect x="3" y="16" width="7" height="5" rx="1" />
    </>,
    p,
  );
export const FolderIcon = (p: IconProps) =>
  stroke(<path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2z" />, p);
export const OverviewIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="3" y="3" width="7" height="7" rx="1" />
      <rect x="14" y="3" width="7" height="7" rx="1" />
      <rect x="14" y="14" width="7" height="7" rx="1" />
      <rect x="3" y="14" width="7" height="7" rx="1" />
    </>,
    p,
  );
export const UpdatesIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="m3 11 18-5v12L3 14v-3z" />
      <path d="M11.6 16.8a3 3 0 1 1-5.8-1.6" />
    </>,
    p,
  );
export const SettingsIcon = (p: IconProps) =>
  stroke(<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6" />, p);
export const SearchIcon = (p: IconProps) =>
  stroke(
    <>
      <circle cx="11" cy="11" r="7" />
      <path d="m20 20-4-4" />
    </>,
    p,
  );
export const PlusIcon = (p: IconProps) => stroke(<path d="M12 5v14M5 12h14" />, { strokeWidth: 2, ...p });
export const CloseIcon = (p: IconProps) => stroke(<path d="M18 6 6 18M6 6l12 12" />, { strokeWidth: 2, ...p });
export const ChevronDownIcon = (p: IconProps) => stroke(<path d="m6 9 6 6 6-6" />, { strokeWidth: 2, ...p });
export const ChevronRightIcon = (p: IconProps) => stroke(<path d="m9 18 6-6-6-6" />, { strokeWidth: 2, ...p });
export const CheckIcon = (p: IconProps) => stroke(<path d="M5 12.5l4.5 4.5L19 7.5" />, { strokeWidth: 2.4, ...p });
export const BellIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
      <path d="M10.3 21a1.9 1.9 0 0 0 3.4 0" />
    </>,
    p,
  );
export const RepeatIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="m17 2 4 4-4 4" />
      <path d="M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4" />
      <path d="M21 13v1a4 4 0 0 1-4 4H3" />
    </>,
    p,
  );
export const PaperclipIcon = (p: IconProps) =>
  stroke(<path d="m21.4 11-9.2 9.2a6 6 0 0 1-8.5-8.5l8.6-8.6a4 4 0 1 1 5.7 5.7l-8.6 8.6a2 2 0 0 1-2.8-2.8l8.5-8.5" />, p);
export const NoteIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
      <path d="M14 2v6h6M8 13h8M8 17h5" />
    </>,
    p,
  );
export const FileIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
      <path d="M14 2v6h6" />
    </>,
    p,
  );
export const ImageIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="3" y="3" width="18" height="18" rx="2" />
      <circle cx="9" cy="9" r="2" />
      <path d="m21 15-3.1-3.1a2 2 0 0 0-2.8 0L6 21" />
    </>,
    p,
  );
export const LinkIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7" />
      <path d="M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7" />
    </>,
    p,
  );
export const TextIcon = (p: IconProps) => stroke(<path d="M4 7V4h16v3M9 20h6M12 4v16" />, p);
export const MicIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="9" y="2" width="6" height="12" rx="3" />
      <path d="M19 10v2a7 7 0 0 1-14 0v-2M12 19v3" />
    </>,
    p,
  );
export const ShareIcon = (p: IconProps) =>
  stroke(
    <>
      <circle cx="18" cy="5" r="3" />
      <circle cx="6" cy="12" r="3" />
      <circle cx="18" cy="19" r="3" />
      <path d="m8.6 13.5 6.8 4M15.4 6.5l-6.8 4" />
    </>,
    p,
  );
export const TrashIcon = (p: IconProps) =>
  stroke(<path d="M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />, p);
export const MoveIcon = (p: IconProps) =>
  stroke(
    <>
      <path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2z" />
      <path d="M10 13h6M13 10l3 3-3 3" />
    </>,
    p,
  );
export const OfflineIcon = (p: IconProps) =>
  stroke(<path d="M2 2l20 20M8.5 16.4a5 5 0 0 1 7 0M5 12.9a10 10 0 0 1 5.2-2.8M19 12.9a10 10 0 0 0-2-1.5M2 8.8a15 15 0 0 1 4.2-2.7M22 8.8A15 15 0 0 0 10.7 5M12 20h.01" />, p);
export const AlertIcon = (p: IconProps) =>
  stroke(
    <>
      <circle cx="12" cy="12" r="10" />
      <path d="M12 8v4M12 16h.01" />
    </>,
    p,
  );
export const MoreIcon = (p: IconProps) =>
  filled(
    <>
      <circle cx="5" cy="12" r="1.8" />
      <circle cx="12" cy="12" r="1.8" />
      <circle cx="19" cy="12" r="1.8" />
    </>,
    p,
  );
export const StarIcon = (p: IconProps & { filled?: boolean }) =>
  p.filled === false
    ? stroke(<path d="M12 2l3.1 6.3 6.9 1-5 4.9 1.2 6.8-6.2-3.2-6.2 3.2 1.2-6.8-5-4.9 6.9-1z" />, p)
    : filled(<path d="M12 2l3.1 6.3 6.9 1-5 4.9 1.2 6.8-6.2-3.2-6.2 3.2 1.2-6.8-5-4.9 6.9-1z" />, p);
export const SparkleIcon = (p: IconProps) =>
  filled(
    <path d="M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z" />,
    p,
  );
export const DisplayIcon = SettingsIcon;
export const ExternalIcon = (p: IconProps) =>
  stroke(<path d="M15 3h6v6M10 14 21 3M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6" />, p);
export const KeyboardIcon = (p: IconProps) =>
  stroke(
    <>
      <rect x="2" y="5" width="20" height="14" rx="2" />
      <path d="M6 9h.01M10 9h.01M14 9h.01M18 9h.01M6 13h.01M18 13h.01M9 15h6" />
    </>,
    p,
  );
