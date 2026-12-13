import { Suspense } from "react";
import { MessagingWorkspace } from "@/components/messaging/MessagingWorkspace";

export default function ParentMessagesPage() {
  return (
    <Suspense fallback={<div className="p-8 text-xs font-mono uppercase">Loading messaging workspace…</div>}>
      <MessagingWorkspace role="PARENT" />
    </Suspense>
  );
}
