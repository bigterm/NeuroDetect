export function PreclinicalBanner() {
  return (
    <div className="bg-[#123f43] text-white px-4 py-1 text-center text-[11px] font-medium tracking-wide">
      <span className="font-semibold uppercase tracking-wider text-[#a3d9d2] mr-2">
        Pre-Clinical Validation Mode:
      </span>
      <span>
        Synthetic algorithmic evaluation only. Do not submit unredacted Protected Health Information (PHI) prior to institutional ethics review.
      </span>
    </div>
  );
}
