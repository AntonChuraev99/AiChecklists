// The chat's place in the shell (DESIGN_SPEC §3.2 / §6.9 / §6.11). Docking rule (§12 pitfall a —
// ONE right slot): ≥ 1024 the open chat is docked beside main and the task details panel turns into
// a drawer over it; "Ask Gisti about this task" closes the details first. Below 1024 the chat is a
// drawer (medium) or a full-screen sheet (compact).
import { ChatPanel } from '../features/chat/ChatPanel';

export function ChatSlot({ open, docked, onClose }: { open: boolean; docked: boolean; onClose: () => void }) {
  return <ChatPanel open={open} docked={docked} onClose={onClose} />;
}
