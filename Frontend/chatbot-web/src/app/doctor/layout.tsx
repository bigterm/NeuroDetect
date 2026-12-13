import type { ReactNode } from "react";
import { DoctorShell } from "@/components/doctor/DoctorShell";

export const metadata = {
  title: "Clinical Command Center | NeuroAI",
  description: "Institutional ASD/ADHD Screening & Clinical Review Workstation",
};

export default function DoctorLayout({ children }: { children: ReactNode }) {
  return <DoctorShell>{children}</DoctorShell>;
}
