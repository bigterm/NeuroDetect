import { cookies } from "next/headers";
import { redirect } from "next/navigation";

const ROLE_DEST: Record<string, string> = {
  ADMIN: "/admin/dashboard",
  DOCTOR: "/doctor/dashboard",
  PARENT: "/parent/dashboard",
};

export default async function Home() {
  const cookieStore = await cookies();
  const session = cookieStore.get("nd_session")?.value;
  const role = cookieStore.get("nd_role")?.value ?? "";

  if (session) {
    redirect(ROLE_DEST[role] ?? "/admin/dashboard");
  }

  redirect("/login");
}
