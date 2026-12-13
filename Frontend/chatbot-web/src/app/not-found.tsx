import Link from "next/link";
import { BrandMark } from "@/components/ui/brand-mark";

export default function NotFound() {
  return (
    <main className="grid min-h-svh place-items-center bg-[#f3f7f6] px-5">
      <section className="w-full max-w-lg rounded-[2rem] border border-[#dce8e5] bg-white p-7 text-center shadow-[0_24px_70px_rgba(20,61,64,0.09)] sm:p-10">
        <div className="flex justify-center"><BrandMark /></div>
        <p className="mt-8 text-sm font-bold uppercase tracking-[0.1em] text-[#738584]">Conversation not found</p>
        <h1 className="mt-3 text-3xl font-semibold tracking-[-0.04em] text-[#173f42]">Check the conversation reference</h1>
        <p className="mt-4 leading-7 text-[#617474]">The link is incomplete or does not use the expected reference format. No assessment was created.</p>
        <Link href="/" className="button-primary mt-7 inline-flex">Return to start</Link>
      </section>
    </main>
  );
}
