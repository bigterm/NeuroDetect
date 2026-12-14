import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  reactCompiler: true,
  devIndicators: false,
  async redirects() {
    return [
      { source: "/admin/ai", destination: "/admin/ai-models", permanent: false },
      { source: "/admin/models", destination: "/admin/ai-models", permanent: false },
      { source: "/admin/assessment", destination: "/admin/assessments", permanent: false },
      { source: "/admin/audit-logs", destination: "/admin/audit", permanent: false },
      { source: "/admin/clinical-reviews", destination: "/admin/cases", permanent: false },
      { source: "/admin/reviews", destination: "/admin/cases", permanent: false },
      { source: "/admin/data", destination: "/admin/ai-models", permanent: false },
      { source: "/admin/data-collection", destination: "/admin/ai-models", permanent: false },
      { source: "/admin/research", destination: "/admin/analytics", permanent: false },
      { source: "/admin/question-bank", destination: "/admin/questionnaires", permanent: false },
      { source: "/admin/questionbank", destination: "/admin/questionnaires", permanent: false },
      { source: "/admin/questions", destination: "/admin/questionnaires", permanent: false },
      { source: "/admin/report", destination: "/admin/reports", permanent: false },
      { source: "/parent/history", destination: "/parent/cases", permanent: false },
      { source: "/parent/reports", destination: "/parent/assessments", permanent: false },
      { source: "/parent/screenings/start", destination: "/parent/screenings", permanent: false },
    ];
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;

