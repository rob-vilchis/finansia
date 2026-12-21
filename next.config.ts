import { withSentryConfig } from "@sentry/nextjs";
import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Telegram and notifications moved under Integraciones; keep old links working.
  async redirects() {
    return [
      { source: "/telegram", destination: "/integraciones/telegram", permanent: true },
      { source: "/notificaciones", destination: "/integraciones/notificaciones", permanent: true },
    ];
  },
  experimental: {
    serverComponentsExternalPackages: ["pdf2json"],
    serverActions: {
      // finansia.app 308-redirects to www.finansia.app. A Server Action posted
      // to the bare domain keeps `Origin: finansia.app` after the redirect, so
      // Next rejects it as a host mismatch unless the bare domain is allowed.
      allowedOrigins: ["finansia.app", "www.finansia.app"],
    },
  },
};

export default withSentryConfig(nextConfig, {
  // For all available options, see:
  // https://www.npmjs.com/package/@sentry/webpack-plugin#options

  org: "roberto-vilchis",

  project: "javascript-nextjs",

  // Only print logs for uploading source maps in CI
  silent: !process.env.CI,

  // For all available options, see:
  // https://docs.sentry.io/platforms/javascript/guides/nextjs/manual-setup/

  // Upload a larger set of source maps for prettier stack traces (increases build time)
  widenClientFileUpload: true,

  // Uncomment to route browser requests to Sentry through a Next.js rewrite to circumvent ad-blockers.
  // This can increase your server load as well as your hosting bill.
  // Note: Check that the configured route will not match with your Next.js middleware, otherwise reporting of client-
  // side errors will fail.
  // tunnelRoute: "/monitoring",

  webpack: {
    // Enables automatic instrumentation of Vercel Cron Monitors. (Does not yet work with App Router route handlers.)
    // See the following for more information:
    // https://docs.sentry.io/product/crons/
    // https://vercel.com/docs/cron-jobs
    automaticVercelMonitors: true,

    // Tree-shaking options for reducing bundle size
    treeshake: {
      // Automatically tree-shake Sentry logger statements to reduce bundle size
      removeDebugLogging: true,
    },
  },
});
