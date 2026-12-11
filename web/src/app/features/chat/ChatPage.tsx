// `/chat` · `/chat/{threadId}` (DESIGN_SPEC §1): the chat is the shell's right slot, not a page.
// The route opens it over Inbox — docked ≥ 1024, a drawer on medium, a full-screen sheet on compact.
import { useNavigate } from '@tanstack/react-router';
import { useEffect } from 'react';
import { useShell } from '../../layout/ShellContext';

export function ChatPage() {
  const shell = useShell();
  const navigate = useNavigate();
  const { setChatOpen } = shell;
  useEffect(() => {
    setChatOpen(true);
    void navigate({ to: '/inbox', replace: true });
  }, [setChatOpen, navigate]);
  return null;
}
