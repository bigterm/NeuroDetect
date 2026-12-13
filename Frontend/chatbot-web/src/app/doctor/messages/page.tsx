import { Suspense } from "react";
import { MessagingWorkspace } from "@/components/messaging/MessagingWorkspace";

export default function DoctorMessagesPage() {
  return (
    <Suspense fallback={<div className="p-8 text-xs font-mono uppercase">Loading messaging workspace…</div>}>
      <MessagingWorkspace role="DOCTOR" />
    </Suspense>
  );
}
