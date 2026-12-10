
const backend = process.env.BACKEND_ORIGIN ?? "http://127.0.0.1:8080";

/** @type {import("next").NextConfig} */
const config = {
  poweredByHeader: false,
  async rewrites() {
    return [
      { source: "/api/v1/:path*", destination: `${backend}/api/v1/:path*` },
      { source: "/actuator/health", destination: `${backend}/actuator/health` },
    ];
  },
};

export default config;
