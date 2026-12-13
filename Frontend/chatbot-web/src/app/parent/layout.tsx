import type { ReactNode } from "react";
import { ParentShell } from "@/components/parent/ParentShell";

export const metadata = {
  title: "Patient & Caregiver Portal | NeuroAI",
  description: "Secure Pediatric Screening & Developmental Assessment Workspace",
};

export default function ParentLayout({ children }: { children: ReactNode }) {
  return <ParentShell>{children}</ParentShell>;
}
