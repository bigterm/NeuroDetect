export default function UnauthorizedPage() {
  return (
    <main
      id="main-content"
      className="flex min-h-svh flex-col items-center justify-center gap-6 px-5 text-center"
    >
      <div className="max-w-sm">
        <p className="text-5xl font-bold text-[#123f43]">403</p>
        <h1 className="mt-3 text-2xl font-semibold tracking-tight text-[#1b4a4d]">
          Access denied
        </h1>
        <p className="mt-3 text-[#526a6b]">
          You do not have permission to view this page. If you believe this is a
          mistake, contact your administrator.
        </p>
        <a
          href="/"
          className="mt-6 inline-block rounded-xl bg-[#123f43] px-6 py-2.5 text-sm font-semibold text-white shadow hover:bg-[#1b5558]"
        >
          Go to home
        </a>
      </div>
    </main>
  );
}
