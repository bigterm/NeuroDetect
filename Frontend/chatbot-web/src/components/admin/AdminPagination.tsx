"use client";

interface AdminPaginationProps {
  page: number;
  totalPages: number;
  totalElements: number;
  size?: number;
  onPageChange: (newPage: number) => void;
  className?: string;
}

export function AdminPagination({
  page,
  totalPages,
  totalElements,
  size = 20,
  onPageChange,
  className = "",
}: AdminPaginationProps) {
  if (totalElements <= 0 || totalPages <= 1) return null;

  const startIdx = page * size + 1;
  const endIdx = Math.min((page + 1) * size, totalElements);

  return (
    <div className={`admin-table-footer ${className}`}>
      <span className="font-mono text-xs uppercase tracking-wider text-[var(--admin-text-muted)]">
        Showing <strong className="text-[var(--admin-text-primary)]">{startIdx}&ndash;{endIdx}</strong> of{" "}
        <strong className="text-[var(--admin-text-primary)]">{totalElements}</strong> records
      </span>

      <div className="flex items-center gap-2">
        <span className="font-mono text-xs text-[var(--admin-text-muted)] mr-2">
          Page {page + 1} of {totalPages}
        </span>
        <button
          type="button"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          className="admin-btn-secondary h-7 px-3 text-xs disabled:opacity-40 disabled:cursor-not-allowed"
          aria-label="Previous page"
        >
          &larr; Prev
        </button>
        <button
          type="button"
          disabled={page >= totalPages - 1}
          onClick={() => onPageChange(page + 1)}
          className="admin-btn-secondary h-7 px-3 text-xs disabled:opacity-40 disabled:cursor-not-allowed"
          aria-label="Next page"
        >
          Next &rarr;
        </button>
      </div>
    </div>
  );
}
