import { redirect } from "next/navigation";

export default async function DoctorAssignedCasesPage({
  searchParams,
}: {
  searchParams?: Promise<{ status?: string }>;
}) {
  const resolved = searchParams ? await searchParams : {};
  if (resolved.status === "AWAITING_REVIEW") {
    redirect("/doctor/reviews");
  }
  redirect("/doctor/patients");
}
