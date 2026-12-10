import { NextResponse, type NextRequest } from "next/server";

const loopback = /^(?:localhost|127\.0\.0\.1|\[::1\])(?::[0-9]{1,5})?$/i;

export function proxy(request: NextRequest) {
  const host = request.headers.get("host") ?? "";
  const origin = request.headers.get("origin");
  const crossOrigin = origin !== null && origin !== `http://${host}` && origin !== `https://${host}`;
  if (!loopback.test(host) || crossOrigin || request.headers.get("sec-fetch-site") === "cross-site") {
    return NextResponse.json({ code: "local_origin_required", detail: "O EiFreela aceita somente acesso local." }, { status: 403 });
  }
  if (origin !== null && (request.nextUrl.pathname.startsWith("/api/v1/") || request.nextUrl.pathname === "/actuator/health")) {
    // This browser origin was already checked against the public-facing loopback host.
    const headers = new Headers(request.headers);
    headers.delete("origin");
    return NextResponse.next({ request: { headers } });
  }
  return NextResponse.next();
}

export const config = { matcher: ["/((?!_next/static|_next/image|favicon.ico).*)"] };
