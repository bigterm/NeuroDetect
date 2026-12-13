export function BrandMark({ compact = false }: { compact?: boolean }) {
  return (
    <span className="inline-flex items-center gap-2.5" aria-label="NeuroDetect">
      <span className="relative grid size-9 shrink-0 place-items-center rounded-[12px] bg-[#123f43] shadow-[0_6px_18px_rgba(18,63,67,0.18)]" aria-hidden="true">
        <span className="absolute left-[9px] top-[9px] size-2.5 rounded-full bg-[#f3b47d]" />
        <span className="absolute bottom-[8px] right-[8px] h-3 w-4 rounded-full rounded-bl-sm border-2 border-[#d8eeeb]" />
      </span>
      {!compact && (
        <span className="text-[1.05rem] font-semibold tracking-[-0.025em] text-[#123f43]">
          NeuroDetect
        </span>
      )}
    </span>
  );
}
